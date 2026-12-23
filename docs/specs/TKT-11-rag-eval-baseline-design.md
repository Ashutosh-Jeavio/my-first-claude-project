# RAG evaluation baseline: design

## Summary for product

**What the customer can do**
- Here the "customer" is the team that builds the question-answering system. They can read real quality scores for it, measured with the real paid services for the first time.
- They can rely on an automatic check that stops a change from being merged when it makes answers too poor, once the first scores are good enough.

**What they'll see**
- One results page with every score from two identical test runs and from a third run that splits the documents with less overlap.
- A plain conclusion: whether the scores pass the minimum, whether they reach the production goal, and whether less overlap makes answers worse.
- A link to a real run of the automatic check.

**Rules and limits**
- Scores are recorded exactly as measured, including low ones.
- The check becomes compulsory only if both identical runs pass the minimum.
- There are five paid runs, about $15 and 75 to 100 minutes in total. These are rough estimates. Repeats after an outage add to that.
- The agent asks for a go-ahead before the first paid run and never opens the file that holds the keys.

**Not included**
- Improving the scores. A low score gets its own piece of work.
- Changing how questions are answered, which AI model answers them, the test questions or the minimum scores.

**Decisions that affect the product**
- Google has retired the AI model named in the system's settings and answers with a newer one instead. The scores measure the system as it runs today, and a separate piece of work updates the setting.
- If the system refuses every question, the result is recorded, the cause gets its own piece of work, and this work waits for it.
- Once the check is compulsory, a change to the answering code can't be merged while a paid service is down, unless the owner switches the rule off.

## Context

TKT-9 (merged as `b7fb932`) built the evaluation sidecar, `run_full_eval.sh`, the `run_rag_evals` tool and the `rag-evals` GitHub check. No real run has happened. The results tables in `docs/evaluation/TKT-9-rag-evaluation.md` are empty, and the page still says the runs happen before TKT-9 is merged. This ticket does the runs, records them and turns the check into a gate.

**Found while designing (2026-12-23):**
- **Gemini.** `application.yml` names `gemini-2.5-flash`. [Google's deprecations page](https://ai.google.dev/gemini-api/docs/deprecations) says it shut down on 2026-12-01 and that requests go to `gemini-3.5-flash-lite`, at that model's price. How the redirect treats `thinking-budget: 0` and `temperature: 0.1` is not known. No call has been made to test it. → D1.
- **PR #5's failed check** was caused by the missing secrets. Its public error annotation says the evaluation "has no keys here". This confirms the ticket's assumption.
- **Required checks are possible.** [GitHub's documentation](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/about-rulesets) says rulesets are available for public repositories on the free plan. This repository is public and has no ruleset yet. This answers the ticket's first open question. A check can be chosen only if it succeeded in the repository in the past seven days.
- **The 0.75 similarity threshold** has never been tried with real Voyage scores. If it refuses every answerable question, faithfulness has no value, the run is `incomplete`, and `compare` rejects it. The ticket doesn't cover this. → D3.
- **`.env` wins over the environment.** The scripts load `.env` after the shell's own variables. A copy of `.env.example` would replace the generated `RAG_EVAL_*` values with `changeme`, and `run_rag_evals` would fail. → D5.

**Project Context.** Secrets come from environment variables or a git-ignored `.env`, and never go into a committed file or a log. Gemini is called only through Spring AI. No code here changes either rule.

The repo is existing code, so no org stack file applies.

## Repos

| Order | Repo | What changes |
|---|---|---|
| 1 | my-first-claude-project | `docs/evaluation/TKT-9-rag-evaluation.md`: results, conclusion and corrected steps. Docs repo. No application, script, dataset or workflow change is merged. A person changes the repository's settings (three secrets, one ruleset). |

## Decisions made during design

| # | Decision | Chosen | Why / notes |
|---|---|---|---|
| D1 | What the baseline measures | The app as it is. The page records the configured model and the one Google says answers. | Human's choice. No code change, and it is what users of the app get today. A separate ticket updates the setting. That pull request touches `application.yml`, so it runs the check itself. |
| D2 | Who does the local runs | The agent, during `/develop`, with keys a person puts in place. It asks for a go-ahead before the first paid run. | Human's choice. Saves over an hour and avoids copying mistakes. The keys are in a file on this machine until clean-up. |
| D3 | No faithfulness score because every answerable question was refused | Stop after baseline 1, record it and draft a ticket for the cause. TKT-11 waits and restarts its runs on the new `main` once that ticket is merged. The check is not required meanwhile. | Human's choice. Runs that can't be compared aren't paid for. |
| D4 | Order of the runs | Baseline 1, stop and look, baseline 2, `run_rag_evals`, overlap 10, compare, delete the database. | Human accepted. `run_rag_evals` still finds the overlap 50 documents, so nothing is reloaded (AC3 is met by deleting the database). |
| D5 | Where the runs happen | One fresh clone of `main`, outside `.claude/workspaces/`, never updated midway. The agent creates its `.env` with generated database settings and three empty key names, and no `RAG_EVAL_*` line. A person fills in the keys. The agent doesn't open the file after that. | Human accepted. All four runs measure one commit, and keys never sit in the folder that commits are made from. |
| D6 | Keys | One set for GitHub and another for the local runs, with spending limits where the provider offers them. | DATA-31. The person creates them. |
| D7 | Incomplete run | Outage or rate limit: re-score with `ragas_eval.py score` when every answer was saved and only scoring failed, otherwise repeat the run. At most two extra tries per run, then ask. Every extra try is listed on the page. | Human accepted. A complete run with low scores is never repeated. |
| D8 | Evidence that the check works (AC5) | A one-line comment in `RetrievalService.java`, pushed to TKT-11's own pull request. The next push removes it, after the check has finished. | Human accepted. The agent may push only to the ticket's own branch. `main`'s files never contain the comment. |
| D9 | Required check | A ruleset on `main` that requires `rag-evals` from GitHub Actions. Branches needn't be up to date. `sidecar-tests` isn't required. No standing bypass. A person adds it after TKT-11 is merged, only if both baselines pass both gates. | Human accepted. Requiring up-to-date branches would cost about $3 per update. The owner can switch the ruleset off during an outage. |
| D10 | Low scores | Recorded as they are. A separate ticket is drafted and the check is not made required. One baseline below one gate is enough. | Ticket AC8. |
| D11 | Retention (DATA-03) | The test database goes after the comparison. A person deletes the clone, with `.env` and raw result files, after TKT-11 is merged. GitHub keeps its result files for 30 days, as TKT-9 set. | Human accepted. All evaluated text is made up. |

**Approaches considered.** *The agent runs the scripts* (chosen) is quickest and copies scores exactly, but keys sit on this machine for a while. *A person runs them* keeps the agent away from the keys, but takes over an hour and several manual commands. Running everything in GitHub Actions would need a workflow change for the overlap run, and the ticket asks for local runs from a fresh clone.

## Run procedure

### Before any paid call

1. **A person:**
   - creates the keys (D6), with a payment method on the Voyage account and a paid tier for Gemini, so that rate limits don't make a run incomplete;
   - adds the repository secrets `ANTHROPIC_API_KEY`, `VOYAGE_API_KEY` and `GEMINI_API_KEY`.
2. **The agent:**
   - clones `main` into a new folder and notes the commit;
   - starts a throwaway database in Docker, using the image digest from `rag-evals.yml`, bound to `127.0.0.1:5432`, with a generated password;
   - creates the sidecar's virtual environment, installs with `--require-hashes` and runs its tests;
   - builds the jar, and checks that ports 5432 and 8080 can be used;
   - writes `.env` as in D5, with a generated `RAG_AUDIT_HMAC_KEY`, and confirms that git ignores it.
3. **A person** fills in the three keys in that `.env` and gives the go-ahead.

Generated values are never printed.

### Local runs

| Step | Command or action | Then |
|---|---|---|
| 1 | `scripts/eval/run_full_eval.sh --label=baseline-1` | Stop and look (table below) |
| 2 | `scripts/eval/run_full_eval.sh --label=baseline-2` | Same check |
| 3 | Start the app and call `run_rag_evals` (below) | Keep the JSON line as evidence for AC4 |
| 4 | `scripts/eval/run_full_eval.sh --overlap=10 --label=overlap-10` | Same check |
| 5 | `ragas_eval.py compare` with the three `metrics.json` files | Record the differences and `worse` |
| 6 | Remove the database container and its volume | AC3 |

**Starting the app for step 3.** `run_rag_evals` needs a running app, and `run_full_eval.sh` stops the one it starts. In one shell, without printing any value:
1. load `.env` with `load_env` from `scripts/tools/_common.sh`;
2. capture a new access key and its hash from `scripts/new_api_key.sh`;
3. capture a reader password from `create_reader.py`, using the sidecar's Python;
4. start the jar with the `eval-api` profile and `RAG_CALLER_RAG_EVAL_KEY_SHA256`, and wait until a request without a key gets 401;
5. export the `RAG_EVAL_*` variables, call `scripts/tools/run_rag_evals.sh`, then stop the app.

**After each run:**

| Result in `metrics.json` | What happens |
|---|---|
| Gate `passed` or `failed` | The run counts. Go on, whatever the scores. |
| `incomplete`, reason `faithfulness has no scored question` | Check that the answerable questions were refused, not lost to errors. If so, D3. If not, treat it as the next row. |
| `incomplete` for any other reason | D7 |
| No file (exit 2) | Fix the setup and start the step again. A rejected key goes back to the person. |

### Recording and the real check

1. The agent pushes the one-line comment (D8). `rag-evals` runs in full. An incomplete run is triggered again with an empty commit, within D7's limit.
2. When it has finished, the agent notes the link, the scores and the result, and confirms that pass or fail matches the scores.
3. The next push removes the comment and adds the results page. The check then reports "not needed", so the pull request can be merged.
4. The page is reviewed and merged.
5. If both baselines pass both gates, a person adds the ruleset (D9), within seven days of the check's last success. The settings are under Interfaces.
6. The agent drafts the follow-up tickets, and a person creates them with `/create`: the Gemini setting in every case, and quality when D3 or D10 applies.
7. After the merge, a person deletes the clone, because no agent is running by then. The agent's report gives its path. The person also revokes the local keys, or keeps them on purpose.

### The results page

`docs/evaluation/TKT-9-rag-evaluation.md` keeps its name, because `CLAUDE.md` and the TKT-9 documents point to it. It changes as follows:
- **Introduction:** the runs happened after TKT-9 was merged, under TKT-11.
- **How to run:** the order of D4, the `.env` rule of D5, the steps to start the app for `run_rag_evals`, and "delete the database, or reload it at overlap 50" kept as the last step.
- **Run details:** date, commit, judge model, and the configured and answering Gemini models with the source for the second.
- **Results:** the existing table. Scores are rounded to 4 decimals. "Difference" is overlap 10 minus the baselines' mean, from `compare`. Counts have no difference.
- **Other runs:** a second table with the scores, gate result and unscored count of `run_rag_evals` and the GitHub run, with its link. Every repeated or re-scored run is listed with its reason.
- **Conclusion:** whether each baseline passes 0.80 and 0.70, whether each meets 0.85 and 0.75, the overlap 10 verdict, and whether the check becomes required.

Scores come from the result files, never from memory or a log. The gate result is the one in the file, which uses unrounded values.

## Interfaces

One repo, so there are no interfaces between repos. Everything used here exists and doesn't change:
- `scripts/eval/run_full_eval.sh [--overlap=<n>] [--label=<text>] [--enforce-gate]`;
- `scripts/tools/run_rag_evals.sh [--dataset=<path>]`, which prints one JSON line;
- `ragas_eval.py score` and `compare`, with exit codes `0` done, `1` gate failed, `2` bad input, `3` incomplete;
- `metrics.json` and `answers.json`, as defined in `docs/specs/TKT-9-rag-evaluation-pipeline-design.md`;
- the `rag-evals` check.

**Repository settings a person makes:**

| Setting | Value |
|---|---|
| Actions secrets | `ANTHROPIC_API_KEY`, `VOYAGE_API_KEY`, `GEMINI_API_KEY` |
| Ruleset | Target: `main`. Enforcement: active. Bypass list: empty. Rule: require status checks to pass, `rag-evals`, source GitHub Actions, "require branches to be up to date" off |

The ruleset also blocks a direct push to `main` of a commit without a passed `rag-evals`.

## Testing

No code is merged, so there is no new automated test. The existing suites must stay green.

| Criterion | How it is shown |
|---|---|
| AC1 | Both baselines' `metrics.json` has RAGAS and judge scores, and at most 1 of 34 questions unscored (5%) |
| AC2 | The `compare` output matches the page |
| AC3 | The database container and its volume are gone |
| AC4 | `run_rag_evals` prints one JSON line with the metrics, and its `dataset_size` is 34 |
| AC5 | The linked GitHub run has scores, and its result agrees with 0.80, 0.70 and completeness |
| AC6 | Every cell and field on the page is filled in and matches the result files |
| AC7 | After the merge, GitHub's public rules for `main` list `rag-evals` as required |
| AC8 | The page shows the low scores, the ticket exists, and no rule requires `rag-evals` |

**Security checks before the results are pushed:**
- A command loads the keys the way the scripts do, looks for each value in the changes to be committed, and prints only yes or no.
- `NoSecretsInRepositoryTest` passes. It scans for known key formats.
- The page holds no question, answer, passage or judge reasoning.
- The final diff against `main` contains only documents.

## Out of scope

- Tuning chunking, retrieval, the similarity threshold or prompts.
- Changing the Gemini model or its settings (its own ticket).
- Changing the gate, the targets, the dataset, the judge model, the scripts or the workflow.
- Filling in `docs/evaluation/TKT-8-query-evaluation.md`.
- Fixing defects the runs uncover, beyond what a run needs to complete. They are listed for separate tickets.
