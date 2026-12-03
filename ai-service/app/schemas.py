"""Pydantic request models for the AI service."""

from typing import Literal

from pydantic import BaseModel, Field

Language = Literal["auto", "python", "cpp", "gp", "generic"]
Provider = Literal["auto", "bedrock", "local"]


class SourceRequest(BaseModel):
    source: str = Field(min_length=1, max_length=100_000)
    language: Language = "auto"


class TestExecutionRequest(BaseModel):
    test_source: str = Field(min_length=1, max_length=100_000)
    source: str | None = Field(default=None, max_length=100_000)
    language: Language = "auto"


class PipelineRequest(BaseModel):
    source: str = Field(min_length=1, max_length=100_000)
    language: Language = "auto"
    provider: Provider = "auto"
    execute: bool = True
    persist: bool = True


DocumentType = Literal["CV", "COVER_LETTER"]


class DraftProfile(BaseModel):
    fullName: str = Field(min_length=1, max_length=200)
    email: str | None = Field(default=None, max_length=320)
    phone: str | None = Field(default=None, max_length=50)
    professionalTitle: str | None = Field(default=None, max_length=200)
    education: str | None = Field(default=None, max_length=2_000)
    preferredLocation: str | None = Field(default=None, max_length=200)
    yearsOfExperience: int | None = Field(default=None, ge=0, le=70)
    skills: list[str] = Field(default_factory=list, max_length=100)


class DraftJob(BaseModel):
    title: str = Field(min_length=1, max_length=300)
    company: str = Field(min_length=1, max_length=300)
    location: str | None = Field(default=None, max_length=300)
    employmentType: str | None = Field(default=None, max_length=100)
    description: str | None = Field(default=None, max_length=50_000)


class DraftRequest(BaseModel):
    type: DocumentType
    profile: DraftProfile
    job: DraftJob
    matchingSkills: list[str] = Field(default_factory=list, max_length=100)
    missingSkills: list[str] = Field(default_factory=list, max_length=100)
