# TestDataIQ: Panel Q&A

Answers are grounded in the repository and the measurements in [EVALUATION_REPORT.md](EVALUATION_REPORT.md).

**Q: Does the generated data use an AI model?**
A: No. `/api/generate` reports `provenance.usesLlm = false`. The model is used only in the analysis step to turn
requirements into rules, and it must call the MCP tools.

**Q: Is the output reproducible?**
A: Yes. The same rules, record count, categories and seed return identical JSON. We checked two runs locally, and
`ReproducibilityTest` asserts it in the test suite.

**Q: How do you know the coverage claim is true?**
A: The response has a `coverage` object. For the reference rule set it reports 14 feasible scenarios, 14 covered,
and an empty uncovered list. Each record is checked by the validation engine, and the mismatch count is 0.

**Q: What happens when the model cannot do what we ask?**
A: Each failure has a stable error code. A model that does not call the tools returns `MCP_TOOLS_NOT_USED`. A
model that does not support tools returns `OPENROUTER_MODEL_UNAVAILABLE`. Rate limits return `OPENROUTER_RATE_LIMITED`.

**Q: What is RAG used for here?**
A: Four curated documents about boundary testing, scenario generation, supported fields and validation operators
are chunked (11 chunks) and embedded. The analysis retrieves the closest chunks and reports their source IDs.
See [RAG_ARCHITECTURE.md](RAG_ARCHITECTURE.md).

**Q: How good is the retrieval?**
A: We have a recorded sample of four manually assessed queries. It is a small sample and is not reproducible
from the repo. We do not claim more than that.

**Q: Is the index rebuilt every time?**
A: No. It is reused when the manifest matches the model, dimensions, chunk size and the document digest. Startup
does not call the embedding API unless `RAG_INDEX_ON_STARTUP=true`, and we verified the reuse path today.

**Q: Is this secure?**
A: Not for shared use. There is no authentication, no authorization and no rate limit. It is intended for a trusted
local or demo machine. See [GOVERNANCE.md](GOVERNANCE.md).

**Q: Where is the API key kept?**
A: In environment variables. The `.env` file is git-ignored. We also redact `sk-` keys and bearer tokens from
error messages. We have not audited the logs.

**Q: How much does an analysis cost?**
A: The live analysis uses one chat call and, when retrieval runs, one embedding call. We have no spend limit in the
application. We did not measure cost per request.

**Q: Is it production-ready?**
A: No. There is no Dockerfile, no hosting setup, no authentication, and no metrics. See [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md)
and [KNOWN_LIMITATIONS.md](KNOWN_LIMITATIONS.md).

**Q: Why did the first browser analysis take three minutes?**
A: We have not confirmed the cause. The likely candidates are free-tier model latency, or the MCP connection being
set up on first use. We did not keep the backend log for that run, so we cannot say which.

**Q: Did the live model call work?**
A: Yes, once, on 2026-12-18. The request returned in 10 seconds with RAG `RETRIEVED`, both MCP tools `SUCCESS`, and
rules accepted. That is one request with one model, not a general result.

**Q: How many tests are there, and did they all pass?**
A: Backend: 383 tests run, 382 passed, 1 skipped (the live-model test, which is opt-in). Frontend: 73 tests passed.
We state the skip rather than reporting 383 passed.

**Q: Does the test suite call the model?**
A: No, by default. The live test is gated by `TESTDATAIQ_LIVE_LLM=true`. The embedding and chat models are faked in other tests.

**Q: What would you do next?**
A: Add authentication, a spend limit, request timing and a deployment package. Expand the knowledge base and evaluate
retrieval on a larger, reproducible query set.

**Q: Does it handle real customer data?**
A: It is designed to generate synthetic data only. Requirement text is sent to the model provider, so real
customer data should not be typed into requirements.
