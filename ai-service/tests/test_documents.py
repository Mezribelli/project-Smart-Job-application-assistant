"""Tests for CV / cover-letter drafts. Bedrock is disabled in conftest; a fake stands in where needed."""

from fastapi.testclient import TestClient

from app.documents import draft_document
from app.main import app
from app.schemas import DraftRequest

client = TestClient(app)

PAYLOAD = {
    "profile": {
        "fullName": "Sami Haddad",
        "email": "sami@example.test",
        "phone": "+216 20 000 000",
        "professionalTitle": "Backend engineer",
        "education": "Software engineering degree, INSAT",
        "preferredLocation": "Tunis",
        "yearsOfExperience": 3,
        "skills": ["Java", "Spring Boot", "Docker"],
    },
    "job": {
        "title": "Payments engineer",
        "company": "Ledgerline",
        "location": "Remote",
        "employmentType": "Full-time",
        "description": "Java services that move money. Kafka experience required.",
    },
    "matchingSkills": ["Java", "Spring Boot"],
    "missingSkills": ["Kafka"],
}


def test_cv_draft_uses_profile_facts_and_never_claims_missing_skills() -> None:
    response = client.post("/api/documents/draft", json={**PAYLOAD, "type": "CV"})

    assert response.status_code == 200
    body = response.json()
    assert body["provider"] == "local"
    assert body["fallback"] is True
    content = body["content"]
    assert content.startswith("Sami Haddad\nBackend engineer\n")
    assert "Key skills for this role\nJava, Spring Boot" in content
    assert "Other skills\nDocker" in content
    assert "Software engineering degree, INSAT" in content
    assert "Kafka" not in content
    assert any("Kafka" in note for note in body["notes"])


def test_cover_letter_is_addressed_to_the_company_and_marks_gaps() -> None:
    response = client.post("/api/documents/draft", json={**PAYLOAD, "type": "COVER_LETTER"})

    content = response.json()["content"]
    assert content.startswith("Dear Ledgerline hiring team,")
    assert "Payments engineer position (Remote)" in content
    assert "Java and Spring Boot, which I use in my work" in content
    assert "[Add one concrete example" in content
    assert "Kafka" not in content
    assert content.rstrip().endswith("+216 20 000 000")


def test_rejects_an_unknown_document_type() -> None:
    response = client.post("/api/documents/draft", json={**PAYLOAD, "type": "RESUME"})

    assert response.status_code == 422


class _FakeBedrock:
    model_id = "fake-model"

    def __init__(self, reply: str | Exception) -> None:
        self.reply = reply
        self.prompts: list[str] = []

    def available(self) -> bool:
        return True

    def complete(self, prompt: str) -> str:
        self.prompts.append(prompt)
        if isinstance(self.reply, Exception):
            raise self.reply
        return self.reply


def test_uses_bedrock_when_available_and_passes_the_honesty_rules() -> None:
    bedrock = _FakeBedrock("Dear Ledgerline hiring team, ...")

    result = draft_document(DraftRequest(**{**PAYLOAD, "type": "COVER_LETTER"}), bedrock=bedrock)

    assert result["provider"] == "bedrock"
    assert result["model"] == "fake-model"
    assert result["fallback"] is False
    assert result["content"] == "Dear Ledgerline hiring team, ...\n"
    prompt = bedrock.prompts[0]
    assert "Never claim the skills the candidate lacks: Kafka" in prompt
    assert "Never invent employers" in prompt


def test_falls_back_to_the_local_writer_when_bedrock_fails() -> None:
    result = draft_document(DraftRequest(**{**PAYLOAD, "type": "CV"}), bedrock=_FakeBedrock(TimeoutError()))

    assert result["provider"] == "local"
    assert result["fallback"] is True
    assert result["content"].startswith("Sami Haddad")
    assert any("Bedrock failed (TimeoutError)" in note for note in result["notes"])
