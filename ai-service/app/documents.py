"""CV and cover-letter drafts tailored to one job.

Uses AWS Bedrock when it is configured. Otherwise, or when the call fails, a deterministic local
writer builds the draft from the same facts. Both only use facts from the request: they never
invent employers, dates, degrees or results, and never claim skills the candidate doesn't list.
Gaps the candidate should fill are marked with [square brackets].
"""

from __future__ import annotations

from typing import Any

from .llm.bedrock_provider import BedrockProvider
from .schemas import DraftRequest

_MAX_DESCRIPTION = 4_000

_PROMPT = """You write job-application documents for a candidate. Write a {kind} for the job below.

Rules:
- Use only the facts given about the candidate. Never invent employers, job titles, dates,
  degrees, certifications, numbers or achievements.
- Where a concrete detail would help but isn't given, write a short placeholder in square
  brackets, e.g. [Add a project where you used Kafka].
- Lead with the skills the candidate has that the job asks for: {matching}.
- Never claim the skills the candidate lacks: {missing}.
- Plain text only, no markdown. {length}
- Return only the document, with no preamble or explanation.

Candidate:
Name: {name}
Title: {title}
Years of experience: {years}
Location: {location}
Email: {email}
Phone: {phone}
Education: {education}
All skills: {skills}

Job:
Title: {job_title}
Company: {company}
Location: {job_location}
Employment type: {employment}
Description:
{description}
"""


def _join(items: list[str]) -> str:
    items = [i.strip() for i in items if i and i.strip()]
    if not items:
        return ""
    if len(items) == 1:
        return items[0]
    return ", ".join(items[:-1]) + " and " + items[-1]


def _years(request: DraftRequest) -> str | None:
    years = request.profile.yearsOfExperience
    if years is None:
        return None
    return "1 year" if years == 1 else f"{years} years"


def _bedrock_prompt(request: DraftRequest) -> str:
    p, j = request.profile, request.job
    cv = request.type == "CV"
    description = (j.description or "Not given.").strip()
    return _PROMPT.format(
        kind="one-page CV" if cv else "cover letter",
        matching=_join(request.matchingSkills) or "none listed",
        missing=_join(request.missingSkills) or "none",
        length=(
            "Sections: name and contact line, profile summary, key skills, experience, education."
            if cv
            else "Three short paragraphs, under 250 words, addressed to the hiring team."
        ),
        name=p.fullName,
        title=p.professionalTitle or "Not given",
        years=_years(request) or "Not given",
        location=p.preferredLocation or "Not given",
        email=p.email or "Not given",
        phone=p.phone or "Not given",
        education=p.education or "Not given",
        skills=_join(p.skills) or "Not given",
        job_title=j.title,
        company=j.company,
        job_location=j.location or "Not given",
        employment=j.employmentType or "Not given",
        description=description[:_MAX_DESCRIPTION],
    )


def _local_cv(request: DraftRequest) -> str:
    p, j = request.profile, request.job
    lines = [p.fullName]
    if p.professionalTitle:
        lines.append(p.professionalTitle)
    contact = [x for x in (p.email, p.phone, p.preferredLocation) if x]
    if contact:
        lines.append(" | ".join(contact))

    summary = p.professionalTitle or "Candidate"
    years = _years(request)
    summary += f" with {years} of experience" if years else ""
    summary += f", applying for the {j.title} role at {j.company}."
    if request.matchingSkills:
        summary += f" Brings {_join(request.matchingSkills)}, which the role asks for."
    lines += ["", "Profile", summary]

    relevant = [s for s in request.matchingSkills if s.strip()]
    relevant_keys = {s.strip().lower() for s in relevant}
    other = [s for s in p.skills if s.strip() and s.strip().lower() not in relevant_keys]
    if relevant:
        lines += ["", "Key skills for this role", ", ".join(relevant)]
    if other:
        lines += ["", "Other skills" if relevant else "Skills", ", ".join(other)]

    lines += [
        "",
        "Experience",
        "[Add each role: title, employer, dates, and one measurable result that relates to this job.]",
        "",
        "Education",
        p.education or "[Add your degree, school and year.]",
    ]
    return "\n".join(lines) + "\n"


def _local_cover_letter(request: DraftRequest) -> str:
    p, j = request.profile, request.job
    intro = f"I'm applying for the {j.title} position"
    intro += f" ({j.location})." if j.location else "."
    if p.professionalTitle:
        years = _years(request)
        intro += f" I'm a {p.professionalTitle}" + (f" with {years} of experience." if years else ".")

    if request.matchingSkills:
        middle = (
            f"Your posting asks for {_join(request.matchingSkills)}, which I use in my work. "
            "[Add one concrete example: a project where you used them and what it achieved.]"
        )
    else:
        middle = "[Explain in two sentences why your background suits this role.]"

    closing = f"I'd welcome the chance to talk about how I can contribute to {j.company}."
    signature = [p.fullName] + [x for x in (p.email, p.phone) if x]
    return "\n".join(
        [f"Dear {j.company} hiring team,", "", intro, "", middle, "", closing, "", "Kind regards,", *signature]
    ) + "\n"


def draft_document(request: DraftRequest, bedrock: BedrockProvider | None = None) -> dict[str, Any]:
    """Return ``{content, provider, model, fallback, notes}`` for one CV or cover letter."""
    notes: list[str] = []
    if request.missingSkills:
        notes.append(
            f"The job also asks for {_join(request.missingSkills)}, which aren't in your profile. "
            "The draft doesn't claim them."
        )

    provider = bedrock or BedrockProvider()
    if provider.available():
        try:
            content = provider.complete(_bedrock_prompt(request))
            if content.strip():
                return {
                    "content": content.strip() + "\n",
                    "provider": "bedrock",
                    "model": provider.model_id,
                    "fallback": False,
                    "notes": notes,
                }
            notes.append("Bedrock returned an empty draft, so the local writer was used.")
        except Exception as error:  # network, throttling, permissions
            notes.append(f"Bedrock failed ({type(error).__name__}), so the local writer was used.")
    else:
        notes.append("Bedrock isn't configured, so the local writer was used.")

    content = _local_cv(request) if request.type == "CV" else _local_cover_letter(request)
    return {"content": content, "provider": "local", "model": None, "fallback": True, "notes": notes}
