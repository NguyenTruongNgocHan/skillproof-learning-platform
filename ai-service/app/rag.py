from __future__ import annotations

import os
from pathlib import Path
from typing import Any

import httpx
import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics.pairwise import cosine_similarity

from .models import ChatRequest, ChatResponse, ContextDocument, RetrievedSource


KNOWLEDGE_DIR = Path(os.getenv("AI_KNOWLEDGE_DIR", "/app/knowledge"))


def _chunks(document: ContextDocument) -> list[dict[str, Any]]:
    paragraphs = [part.strip() for part in document.content.split("\n\n") if part.strip()]
    chunks: list[dict[str, Any]] = []
    for index, paragraph in enumerate(paragraphs):
        for start in range(0, len(paragraph), 1200):
            chunks.append({
                "id": f"{document.id}:{index}:{start // 1200}",
                "document_id": document.id,
                "title": document.title,
                "url": document.url,
                "content": paragraph[start:start + 1200],
            })
    return chunks


def load_platform_knowledge() -> list[ContextDocument]:
    documents = []
    if not KNOWLEDGE_DIR.exists():
        return documents
    for path in sorted(KNOWLEDGE_DIR.glob("*.md")):
        text = path.read_text(encoding="utf-8").strip()
        if text:
            documents.append(ContextDocument(id=f"kb:{path.stem}", title=path.stem.replace("-", " ").title(), content=text))
    return documents


def retrieve(query: str, documents: list[ContextDocument], limit: int = 5) -> tuple[list[dict[str, Any]], list[RetrievedSource]]:
    chunks = [chunk for document in documents for chunk in _chunks(document)]
    if not chunks:
        return [], []
    vectorizer = TfidfVectorizer(ngram_range=(1, 2), sublinear_tf=True, strip_accents="unicode")
    try:
        matrix = vectorizer.fit_transform([chunk["content"] for chunk in chunks] + [query])
        scores = cosine_similarity(matrix[:-1], matrix[-1]).reshape(-1)
    except ValueError:
        scores = np.zeros(len(chunks))
    indices = sorted(range(len(chunks)), key=lambda index: (-float(scores[index]), chunks[index]["id"]))[:limit]
    selected = [
        {**chunks[index], "relevance": float(scores[index])}
        for index in indices if float(scores[index]) > 0
    ]
    sources_by_id: dict[str, RetrievedSource] = {}
    for chunk in selected:
        doc_id = chunk["document_id"]
        relevance = max(chunk["relevance"], sources_by_id[doc_id].relevance if doc_id in sources_by_id else 0)
        sources_by_id[doc_id] = RetrievedSource(
            id=doc_id,
            title=chunk["title"],
            url=chunk["url"],
            relevance=round(float(relevance), 4),
        )
    sources = sorted(sources_by_id.values(), key=lambda source: (-source.relevance, source.id))
    return selected, sources


async def answer(request: ChatRequest) -> ChatResponse:
    latest_question = request.messages[-1].content
    knowledge = load_platform_knowledge()
    # Callers may provide current, already-authorized published course context. This keeps
    # database access and ACL decisions in the Spring application.
    knowledge.extend(request.context_documents)
    selected, sources = retrieve(latest_question, knowledge)
    if not selected:
        raise RuntimeError("No relevant knowledge was retrieved for this question")

    context = "\n\n".join(
        f"[Source {chunk['id']} | {chunk['title']}]\n{chunk['content']}"
        for chunk in selected
    )
    system = (
        "You are SkillProof's learning assistant. Answer in the same language as the learner. "
        "Use only the supplied retrieved context for claims about SkillProof features, course "
        "content, deadlines, permissions, payments, certificates, and policies. If the context "
        "does not contain the answer, say so and suggest the relevant page or support path. "
        "Never claim to enroll, pay, submit, grade, issue/revoke a certificate, change access, "
        "or modify a profile. You may explain how the learner can do these actions. Include "
        "source titles inline when useful. Keep answers actionable and concise."
    )
    messages = [{"role": "system", "content": system + "\n\nRetrieved context:\n" + context}]
    messages.extend({"role": message.role, "content": message.content} for message in request.messages[-8:])
    base_url = os.getenv("OLLAMA_BASE_URL", "http://ollama:11434").rstrip("/")
    model = os.getenv("OLLAMA_CHAT_MODEL", "qwen2.5:3b-instruct")
    timeout = float(os.getenv("OLLAMA_TIMEOUT_SECONDS", "90"))
    async with httpx.AsyncClient(timeout=timeout) as client:
        response = await client.post(
            f"{base_url}/api/chat",
            json={"model": model, "messages": messages, "stream": False, "options": {"temperature": 0.2}},
        )
        response.raise_for_status()
        payload = response.json()
    answer_text = str(payload.get("message", {}).get("content", "")).strip()
    if not answer_text:
        raise RuntimeError("The configured language model returned an empty answer")
    return ChatResponse(answer=answer_text, sources=sources, model=model)
