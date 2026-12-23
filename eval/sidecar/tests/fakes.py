import asyncio

import rag_eval  # noqa: F401  (sets the no-tracking variables before ragas loads)
from ragas.embeddings.base import BaseRagasEmbedding
from ragas.llms.base import InstructorBaseRagasLLM


class ScriptedLlm(InstructorBaseRagasLLM):
    """Answers each request from a list kept per response type."""

    def __init__(self, replies):
        self.replies = {name: list(items) for name, items in replies.items()}
        self.prompts = []

    def generate(self, prompt, response_model):
        return asyncio.run(self.agenerate(prompt, response_model))

    async def agenerate(self, prompt, response_model):
        self.prompts.append(prompt)
        return response_model.model_validate(self.replies[response_model.__name__].pop(0))


class SameVector(BaseRagasEmbedding):
    def embed_text(self, text, **kwargs):
        return [1.0, 0.0]

    async def aembed_text(self, text, **kwargs):
        return [1.0, 0.0]
