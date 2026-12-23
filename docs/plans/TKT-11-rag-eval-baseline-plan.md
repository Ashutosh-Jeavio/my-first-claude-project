# RAG Evaluation Baseline Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Run the RAG evaluation with the real services, record the baseline on the results page, show the `rag-evals` check working, and hand over what a person does after the merge.

**Architecture:** No code is merged. The paid runs happen in one fresh clone of `main` outside the pipeline's workspaces, with keys a person puts in its git-ignored `.env`. Only documents are committed, from the ticket's workspace, plus one comment line that triggers the GitHub check and is removed by the next push.

**Tech Stack:** Git Bash, Docker (`ankane/pgvector`), Java and the Maven wrapper, Python 3.13 (the sidecar in `eval/sidecar`), GitHub Actions.

**Spec:** `docs/specs/TKT-11-rag-eval-baseline-design.md`

## Global Constraints

- **Keys:** never print, echo, paste or commit a key or a generated password. Never run `set -x`. After a person has filled in `.env`, never open it (no `cat`, `grep`, editor or file read). Scripts may load it.
- **Gate:** faithfulness >= 0.80, context precision >= 0.70, at most 1 of 34 questions unscored (5%). Targets: 0.85 and 0.75. The verdict comes from `metrics.json` (unrounded values), never from a rounded score.
- **Judge:** `claude-sonnet-5-6`, effort `medium`. Overlap stays 50; 10 is for one run only.
- **Nothing changes to raise a score:** no edit to code, prompts, dataset, scripts, workflow or thresholds. Defects are listed for separate tickets.
- **A counted run is never repeated.** Before any paid step, read `$RUN/runs.md`; skip what it already lists as counted. This holds on a retry of `/develop` too.
- **Extra tries (D7):** at most two per run, then ask. Every one is listed on the page with its reason.
- **Two folders.** `RUN="$HOME/tkt11-eval-run"` holds the clone (`$RUN/repo`), helper scripts, logs and result copies. It is never committed. The other folder, called `WORK` below, is this repository's folder in the ticket's workspace, on the ticket branch. Commits are made only in `WORK`. Shell variables don't persist between commands: set `RUN` and `WORK` in each one.
- **Long commands:** a paid run takes 15 to 20 minutes. Run it in the background and wait for it to finish.
- **Environment:** start every paid command with `unset ANTHROPIC_BASE_URL ANTHROPIC_AUTH_TOKEN ANTHROPIC_CUSTOM_HEADERS RAG_CHUNKING_OVERLAP RAG_EVAL_API_URL`. The judge's client would otherwise send its calls wherever the shell points.
- **Scores** are copied from result files, never from memory or a log.

## Review Focus

1. An address or token already set in the shell (`ANTHROPIC_BASE_URL`) sends judge calls somewhere else. Expected: unset before every paid command (Tasks 2 to 4).
2. A rejected or rate-limited Gemini key shows as question errors, which can look like "every question refused". Expected: D3 applies only when `unscored` is empty and `refusals.wrong` is 29; otherwise D7 (Task 2, Step 3).
3. A failed or re-scored run leaves several folders under `target/eval/`. Expected: the page and `compare` use only the folders `runs.md` marks as counted (Task 4, Step 3).
4. A score such as 0.79996 prints as 0.8000 and still fails. Expected: the conclusion follows the file's gate and target results (Task 6, Step 2).
5. The check turns green because it was "not needed", not because scores passed. Expected: AC5 is met only by a run that produced a `rag-eval-results` artifact (Task 5, Step 4).

---

## Repo map

| Order | Repo | Tasks | What changes |
|---|---|---|---|
| 1 | my-first-claude-project | 1–7 | `docs/evaluation/TKT-9-rag-evaluation.md`: results, conclusion, corrected steps. A temporary one-line comment in `RetrievalService.java`. A person adds three secrets and, after the merge, one ruleset. |

## Repo 1: my-first-claude-project

### Task 1 [my-first-claude-project]: Free preparation and the keys

**Files:**
- Create (outside the repository): `$RUN/repo` (clone), `$RUN/repo/.env`, `$RUN/runs.md`, `$RUN/runs.py`, `$RUN/serve_and_call.sh`, `$RUN/check_keys.sh`

**Interfaces:**
- Produces: `$RUN` with a built clone, a running database container named `tkt11-pgvector`, the sidecar's `.venv`, and the three helpers below.

Nothing here costs money. If `$RUN/repo` already exists with counted runs in `runs.md`, reuse it and never update it.

- [ ] **Step 1: Clone `main` and note the commit**

```bash
RUN="$HOME/tkt11-eval-run"; mkdir -p "$RUN" && git clone --branch main https://github.com/Ashutosh-Jeavio/my-first-claude-project.git "$RUN/repo" && git -C "$RUN/repo" rev-parse HEAD
```
Write the commit and the date as the first lines of `$RUN/runs.md`.

- [ ] **Step 2: Install the sidecar, run the existing tests, build**

```bash
cd "$HOME/tkt11-eval-run/repo" && python -m venv eval/sidecar/.venv \
  && eval/sidecar/.venv/Scripts/python.exe -m pip install --require-hashes -r eval/sidecar/requirements.txt \
  && eval/sidecar/.venv/Scripts/python.exe -m pytest eval/sidecar -q \
  && ./mvnw -q verify && ./mvnw -q -DskipTests package && ls target/rag-system-*.jar
```
Expected: the sidecar tests and `verify` pass and one jar is listed. `python` must be 3.13. A failure here stops the ticket: report it, change no code.

- [ ] **Step 3: Check the ports, then write `.env` and start the database**

```bash
for port in 5432 8080; do if (exec 3<>/dev/tcp/127.0.0.1/$port) 2>/dev/null; then echo "port $port is in use"; else echo "port $port is free"; fi; done
```
Both must be free; if not, ask the person to free them. Then, in one command (the password is never printed or put on a command line):

```bash
cd "$HOME/tkt11-eval-run/repo" || exit 1
[ -e .env ] && { echo ".env exists, leave it"; exit 1; }
db_password="$(openssl rand -hex 24)"
( umask 077
  { printf 'PGVECTOR_URL=jdbc:postgresql://127.0.0.1:5432/postgres\n'
    printf 'PGVECTOR_USER=postgres\n'
    printf 'PGVECTOR_PASSWORD=%s\n' "$db_password"
    printf 'RAG_AUDIT_HMAC_KEY=%s\n' "$(openssl rand -base64 48 | tr -d '\r\n')"
    printf 'ANTHROPIC_API_KEY=\nVOYAGE_API_KEY=\nGEMINI_API_KEY=\n'
  } > .env )
git check-ignore -q .env && echo ".env is ignored by git"
POSTGRES_PASSWORD="$db_password" docker run -d --name tkt11-pgvector -p 127.0.0.1:5432:5432 -e POSTGRES_PASSWORD \
  ankane/pgvector@sha256:956744bd14e9cbdf639c61c2a2a7c7c2c48a9c8cdd42f7de4ac034f4e96b90f8
for _ in $(seq 1 60); do docker exec tkt11-pgvector pg_isready -h 127.0.0.1 -U postgres && break; sleep 1; done
```
Expected: `.env is ignored by git`, then `accepting connections`. There is no `RAG_EVAL_*` line: `.env` wins over the environment and would replace the generated values.

- [ ] **Step 4: Write the three helpers**

`$RUN/runs.py`, which prints each run without any question or answer:

```python
"""Prints one JSON line for each metrics.json under the folder given."""
import json
import sys
from pathlib import Path

for path in sorted(Path(sys.argv[1]).glob("*/metrics.json")):
    metrics = json.loads(path.read_text(encoding="utf-8"))
    shown = {key: metrics[key] for key in ("run", "ragas", "judge", "refusals", "unscored")}
    shown["gate"] = metrics["gate"]["status"]
    shown["failures"] = metrics["gate"]["failures"]
    shown["target_met"] = metrics["production_target"]["met"]
    print(json.dumps({"folder": path.parent.name} | shown))
```

`$RUN/serve_and_call.sh <output file>`, run from the clone's root, which starts the app, calls `run_rag_evals` once and stops the app:

```bash
#!/usr/bin/env bash
set -euo pipefail
. scripts/tools/_common.sh
load_env
out="${1:?give the output file}"
if (exec 3<>/dev/tcp/127.0.0.1/8080) 2>/dev/null; then echo "Port 8080 is already in use" >&2; exit 2; fi
key_lines="$(scripts/new_api_key.sh)"
api_key="$(sed -n 's/^key (shown once): *//p' <<<"$key_lines")"
key_hash="$(sed -n 's/^key-sha256: *//p' <<<"$key_lines")"
reader_password="$("$(sidecar_python)" eval/sidecar/create_reader.py | tr -d '\r')"
app_pid=""
trap '[ -z "$app_pid" ] || { kill "$app_pid" 2>/dev/null; wait "$app_pid" 2>/dev/null; } || true' EXIT
RAG_CALLER_RAG_EVAL_KEY_SHA256="$key_hash" java -jar "$(find_jar)" --spring.profiles.active=eval-api >../app.log 2>&1 &
app_pid=$!
status=""
for _ in $(seq 1 120); do
  kill -0 "$app_pid" 2>/dev/null || { echo "The app stopped while starting" >&2; exit 2; }
  status="$(curl -s -o /dev/null -w '%{http_code}' -X POST http://127.0.0.1:8080/api/query || true)"
  [ "$status" = "401" ] && break
  sleep 1
done
[ "$status" = "401" ] || { echo "The app didn't answer within 120 seconds" >&2; exit 2; }
(
  export RAG_EVAL_API_URL="http://127.0.0.1:8080" RAG_EVAL_API_KEY="$api_key"
  export RAG_EVAL_DB_URL="$PGVECTOR_URL" RAG_EVAL_DB_USER=rag_eval_reader
  export RAG_EVAL_DB_PASSWORD="$reader_password"
  scripts/tools/run_rag_evals.sh >"$out"
)
```

`$RUN/check_keys.sh`, run from `WORK` after `git add`, which prints only yes or no:

```bash
#!/usr/bin/env bash
set -euo pipefail
work="$(pwd)"
cd "$HOME/tkt11-eval-run/repo"
. scripts/tools/_common.sh
load_env
cd "$work"
changes="$(git diff --cached origin/main)"
found=no
for name in ANTHROPIC_API_KEY VOYAGE_API_KEY GEMINI_API_KEY PGVECTOR_PASSWORD RAG_AUDIT_HMAC_KEY; do
  value="${!name:-}"
  [ -n "$value" ] || { echo "$name is empty, nothing was checked" >&2; exit 2; }
  if grep -qF -f <(printf '%s\n' "$value") <<<"$changes"; then found=yes; fi
done
echo "key found: $found"
```

- [ ] **Step 5: Stop and ask the person** (`NEEDS INPUT`)

Give the full path of `$RUN/repo/.env` and ask them to:
1. create two sets of keys, one for GitHub and one for this machine, with spending limits where offered (DATA-31), a payment method on Voyage and a paid tier for Gemini;
2. add the repository secrets `ANTHROPIC_API_KEY`, `VOYAGE_API_KEY` and `GEMINI_API_KEY` (Settings, Secrets and variables, Actions);
3. fill the three local keys into that `.env`, without pasting any key into the chat;
4. give the go-ahead for five paid runs (about $15 and 75 to 100 minutes, more if a run is repeated).

Don't go on without the go-ahead. No commit: nothing in the repository changes.

### Task 2 [my-first-claude-project]: Baseline 1, then stop and look

**Interfaces:**
- Consumes: `$RUN` from Task 1.
- Produces: `$RUN/baseline-1.json`, a folder under `$RUN/repo/target/eval/` with `answers.json` and `metrics.json`, and a `runs.md` line `baseline-1 | <folder> | counted`.

- [ ] **Step 1: Run it** (in the background)

```bash
unset ANTHROPIC_BASE_URL ANTHROPIC_AUTH_TOKEN ANTHROPIC_CUSTOM_HEADERS RAG_CHUNKING_OVERLAP RAG_EVAL_API_URL
RUN="$HOME/tkt11-eval-run"; cd "$RUN/repo" && scripts/eval/run_full_eval.sh --label=baseline-1 >"$RUN/baseline-1.json" 2>"$RUN/baseline-1.log"; echo "exit $?"
```

- [ ] **Step 2: Read the result**

```bash
RUN="$HOME/tkt11-eval-run"; python -I "$RUN/runs.py" "$RUN/repo/target/eval"
```
Expected: a line with `run.label` `baseline-1`, `run.dataset_size` 34 and `run.commit` equal to the clone's commit.

- [ ] **Step 3: Decide what happens**

Add every try to `runs.md`, as `<label> | <folder> | counted` or `<label> | <folder> | not counted: <reason>`.

| Result | What to do |
|---|---|
| `gate` is `passed` or `failed` | The run counts, whatever the scores. Go on. |
| `incomplete`, `faithfulness has no scored question`, `unscored` empty and `refusals.wrong` 29 | Every answerable question was refused (D3). Stop: see Step 4. |
| `incomplete` for any other reason | D7. If `answers.json` has 34 entries and every `error` is null, only scoring failed: re-score (command below). Otherwise run Step 1 again. |
| No `metrics.json` (exit 2) | Read the end of the log, fix the setup, run Step 1 again. A rejected or empty key goes back to the person. |

Re-score command (paid), with the folder of the failed run:

```bash
unset ANTHROPIC_BASE_URL ANTHROPIC_AUTH_TOKEN ANTHROPIC_CUSTOM_HEADERS
RUN="$HOME/tkt11-eval-run"; cd "$RUN/repo" && . scripts/tools/_common.sh && load_env \
  && "$(sidecar_python)" eval/sidecar/ragas_eval.py score --answers target/eval/<folder>/answers.json >"$RUN/rescore.json" 2>"$RUN/rescore.log"; echo "exit $?"
```
Count of saved answers and errors: `python -I -c "import json,sys;a=json.load(open(sys.argv[1],encoding='utf-8'))['answers'];print(len(a),sum(bool(x['error']) for x in a))" "$RUN/repo/target/eval/<folder>/answers.json"`.

- [ ] **Step 4: Only when D3 applies**

Delete the database (Task 4, Step 4). Put the counts and the gate reasons in a PR description section `Run stopped`, draft the ticket "Every answerable question is refused" (cause: the 0.75 similarity threshold has not been tried with real Voyage scores) for the person to create with `/create`, and stop. Once that ticket is merged, the person deletes `$RUN` and TKT-11 restarts from Task 1 on the new `main`. The check is not made required.

No commit: nothing in the repository changes.

### Task 3 [my-first-claude-project]: Baseline 2 and `run_rag_evals`

**Interfaces:**
- Consumes: `$RUN`, `serve_and_call.sh`.
- Produces: counted lines `baseline-2` and `run_rag_evals` in `runs.md`, and `$RUN/run_rag_evals.json`.

- [ ] **Step 1: Run baseline 2** as Task 2, Steps 1 to 3, with `--label=baseline-2` and the files `baseline-2.json` and `baseline-2.log`. `run_full_eval.sh` stops the app it started.

- [ ] **Step 2: Call `run_rag_evals` against the running app** (in the background)

```bash
unset ANTHROPIC_BASE_URL ANTHROPIC_AUTH_TOKEN ANTHROPIC_CUSTOM_HEADERS RAG_CHUNKING_OVERLAP RAG_EVAL_API_URL
RUN="$HOME/tkt11-eval-run"; cd "$RUN/repo" && bash "$RUN/serve_and_call.sh" "$RUN/run_rag_evals.json" 2>"$RUN/run_rag_evals.log"; echo "exit $?"
```
The database still holds baseline 2's overlap 50 documents, so nothing is loaded.

- [ ] **Step 3: Check AC4**

```bash
RUN="$HOME/tkt11-eval-run"; python -I -c "import json,sys;m=json.loads(open(sys.argv[1],encoding='utf-8').read());print(m.get('error') or (m['run']['dataset_size'],m['gate']['status'],m['ragas']))" "$RUN/run_rag_evals.json"; wc -l < "$RUN/run_rag_evals.json"
```
Expected: `34`, a gate status, the three RAGAS scores, and one line. An `error` object or an `incomplete` run follows D7. Record its `target/eval` folder in `runs.md` (in `runs.py`'s output its `run.label` is empty).

No commit.

### Task 4 [my-first-claude-project]: Overlap 10, compare, delete the database

**Interfaces:**
- Consumes: the counted baseline folders in `runs.md`.
- Produces: a counted line `overlap-10`, `$RUN/compare.json`, no database.

- [ ] **Step 1: Run overlap 10** as Task 2, Steps 1 to 3, with `--overlap=10 --label=overlap-10` and the files `overlap-10.json` and `overlap-10.log`. An extra try keeps `--overlap=10`.

- [ ] **Step 2: Check that all three used one commit**

Run `runs.py` (Task 2, Step 2). The counted `baseline-1`, `baseline-2` and `overlap-10` lines have the same `run.commit`, `run.judge_model`, `run.effort`, `run.ragas_version` and `run.dataset_size`.

- [ ] **Step 3: Compare the counted folders**

```bash
RUN="$HOME/tkt11-eval-run"; cd "$RUN/repo" && eval/sidecar/.venv/Scripts/python.exe eval/sidecar/ragas_eval.py compare \
  --baseline target/eval/<baseline-1>/metrics.json --baseline target/eval/<baseline-2>/metrics.json \
  --candidate target/eval/<overlap-10>/metrics.json | tee "$RUN/compare.json"
```
Expected: one JSON line with `metrics` and `worse`.

- [ ] **Step 4: Delete the database and its volume** (AC3, D11)

```bash
volume="$(docker inspect -f '{{range .Mounts}}{{.Name}}{{end}}' tkt11-pgvector)"; docker rm -f -v tkt11-pgvector
docker ps -a --filter name=tkt11-pgvector --format '{{.Names}}'; [ -z "$volume" ] || docker volume ls -q --filter "name=$volume"
```
Expected: nothing is listed after the removed container's name.

No commit.

### Task 5 [my-first-claude-project]: Show the GitHub check working

**Files:**
- Modify (in `WORK`, temporary): `src/main/java/com/capstone/rag/retrieval/RetrievalService.java`, directly above the `@Override` of `retrieve`

**Interfaces:**
- Produces: the run's link, `$RUN/ci/metrics.json`, and whether pass or fail matches the scores.

- [ ] **Step 1: Add exactly this line**

```java
  // TKT-11: temporary, makes rag-evals run in full; the next commit removes it.
```

- [ ] **Step 2: Check the format, commit and push**

```bash
cd "$WORK" && ./mvnw -q spotless:check && git add src/main/java/com/capstone/rag/retrieval/RetrievalService.java \
  && git commit -m "test(retrieval): TKT-11 temporary comment to run rag-evals" && git push origin docs/TKT-11-record-rag-eval-baseline
```
Expected: the push succeeds and the PR starts the `rag-evals` and `sidecar-tests` checks.

- [ ] **Step 3: Wait for the run to finish** (PR check runs). Push nothing until it has: a new push cancels it.

- [ ] **Step 4: Collect the result file**

Ask the person (`NEEDS INPUT`) to open the run, download the `rag-eval-results` artifact, and unzip it into `$RUN/ci/` (give the full path). No artifact means nothing was evaluated: read the check's error. Missing secrets are fixed by the person and the check re-run; that isn't an extra try.

```bash
RUN="$HOME/tkt11-eval-run"; find "$RUN/ci" -name metrics.json; python -I "$RUN/runs.py" "$RUN/ci"
```
If `find` shows the file more than one folder below `$RUN/ci`, give `runs.py` the folder that holds the run folder.
Expected: `run.label` `pr-<PR number>`, `dataset_size` 34.

- [ ] **Step 5: Confirm the result matches the scores** (AC5)

The check succeeded exactly when `gate` is `passed`; it failed when `gate` is `failed` or `incomplete`. An `incomplete` run is triggered again with `git commit --allow-empty -m "test(retrieval): TKT-11 run rag-evals again"` and a push, within D7's limit. Record the link and the run in `runs.md`.

### Task 6 [my-first-claude-project]: Results page, comment removed, security checks, push

**Files:**
- Modify: `docs/evaluation/TKT-9-rag-evaluation.md` (whole file)
- Modify: `src/main/java/com/capstone/rag/retrieval/RetrievalService.java` (remove Task 5's line)

**Interfaces:**
- Consumes: the counted `metrics.json` files, `$RUN/compare.json`, `$RUN/ci/`, `runs.md`.

- [ ] **Step 1: Remove the comment line**

`git diff origin/main -- src/` in `WORK` prints nothing afterwards.

- [ ] **Step 2: Write the page**

Fill every `<...>` from the source named under the block. Scores have 4 decimals.

````markdown
# TKT-9 RAG evaluation (AC2, AC4)

The evaluation was run with the real services after TKT-9 was merged, under TKT-11. Overlap stays 50.

## How to run

1. Work in a fresh clone of `main`, and don't update it between runs.
2. Put `VOYAGE_API_KEY`, `GEMINI_API_KEY`, `ANTHROPIC_API_KEY`, `RAG_AUDIT_HMAC_KEY`, `PGVECTOR_URL`,
   `PGVECTOR_USER` and `PGVECTOR_PASSWORD` in the clone's `.env`. Don't copy `.env.example` and add no
   `RAG_EVAL_*` line: `.env` wins over the environment and would replace the values the scripts make.
   If the shell sets `ANTHROPIC_BASE_URL` or `ANTHROPIC_AUTH_TOKEN`, unset it.
3. Create the sidecar's environment: `python -m venv eval/sidecar/.venv`, then with that
   environment's Python `python -m pip install --require-hashes -r eval/sidecar/requirements.txt`.
4. Use a database that may receive the made-up evaluation documents (tenant `eval`), with port 8080
   free.
5. Run `scripts/eval/run_full_eval.sh --label=baseline-1`. If every answerable question was refused,
   stop here.
6. Run `scripts/eval/run_full_eval.sh --label=baseline-2`.
7. Call `run_rag_evals`, which needs a running app:
   1. load `.env` with `load_env` from `scripts/tools/_common.sh`;
   2. capture a new access key and its hash from `scripts/new_api_key.sh`;
   3. capture a reader password from `eval/sidecar/create_reader.py`, with the sidecar's Python;
   4. start the jar with `--spring.profiles.active=eval-api` and `RAG_CALLER_RAG_EVAL_KEY_SHA256`, and
      wait until a request to `/api/query` without a key gets 401;
   5. export the `RAG_EVAL_*` variables, run `scripts/tools/run_rag_evals.sh`, then stop the app.
8. Run `scripts/eval/run_full_eval.sh --overlap=10 --label=overlap-10`.
9. Compare, giving each run's `target/eval/<timestamp>/metrics.json`, with the sidecar's Python:
   `python eval/sidecar/ragas_eval.py compare --baseline <baseline-1> --baseline <baseline-2> --candidate <overlap-10>`.
10. Delete the database, or load the documents again at overlap 50: leave `RAG_CHUNKING_OVERLAP`
    unset, put the variables from step 2 in the environment (the app doesn't read `.env`) and run
    `java -jar target/rag-system-*.jar --spring.profiles.active=eval --rag.evaluation.mode=ingest-only`.

A candidate is worse when a gated score falls below the baselines' mean by more than the two
baselines differ.

## Run details

- Date: <date>
- Commit: <commit>
- Judge model: <judge model>, effort <effort>, RAGAS <version>
- Configured Gemini model: `gemini-2.5-flash`
- Answering Gemini model: `gemini-3.5-flash-lite`, according to
  [Google's deprecations page](https://ai.google.dev/gemini-api/docs/deprecations) (read <date read>):
  the configured model was shut down on 2026-12-01. This was not confirmed from a reply.

## Results

| Measure | Baseline 1 | Baseline 2 | Overlap 10 | Difference |
|---|---|---|---|---|
| RAGAS faithfulness | | | | |
| RAGAS context precision | | | | |
| RAGAS answer relevancy | | | | |
| Judge faithfulness | | | | |
| Judge completeness | | | | |
| Judge appropriate uncertainty | | | | |
| Refusals (correct / wrong / missed) | | | | - |
| Unscored questions | | | | - |

Gate: baseline 1 <status>, baseline 2 <status>, overlap 10 <status>.

## Other runs

| Run | RAGAS faithfulness | RAGAS context precision | RAGAS answer relevancy | Judge faithfulness | Judge completeness | Judge appropriate uncertainty | Gate | Unscored |
|---|---|---|---|---|---|---|---|---|
| `run_rag_evals` | | | | | | | | |
| [GitHub `rag-evals`](<run link>) | | | | | | | | |

Repeated or re-scored runs: <one line each with its reason, or "None.">

## Conclusion

- Gate (faithfulness 0.80, context precision 0.70): baseline 1 <passes|fails>, baseline 2 <passes|fails>.
- Production target (0.85, 0.75): baseline 1 <meets|misses> it, baseline 2 <meets|misses> it.
- Overlap 10 is <worse|not worse> than overlap 50.
- `rag-evals` <becomes|does not become> a required check on `main`.
````

Sources: date and commit are `run.started_at` (date part) and `run.commit` of baseline 1; judge, effort and RAGAS version are its `run`. Columns 1 to 3 are `ragas`, `judge`, `refusals` and the length of `unscored` of the counted files. Difference is `metrics.<name>.difference` in `compare.json` (`judge_<name>` for the judge rows). Gate is `gate`; target is `target_met`; the verdict is `worse`. The check becomes required only when both baselines are `passed`. Before writing the Gemini line, open the linked page and confirm it still says this; if it doesn't, ask the person. Add no question, answer, passage or judge reasoning.

- [ ] **Step 3: Run the security checks** (from `WORK`)

```bash
cd "$WORK" && git add docs/evaluation/TKT-9-rag-evaluation.md src/main/java/com/capstone/rag/retrieval/RetrievalService.java \
  && bash "$HOME/tkt11-eval-run/check_keys.sh" \
  && ./mvnw -q test -Dtest=NoSecretsInRepositoryTest \
  && git diff --cached --name-only origin/main
```
Expected: `key found: no`, the test passes, and every listed path starts with `docs/`. `key found: yes` means stop: commit nothing and tell the person to revoke that key.

- [ ] **Step 4: Check the page against the files** (AC2, AC6)

Run `runs.py` on `$RUN/repo/target/eval` and on `$RUN/ci` again, and compare every cell and field with its output and `compare.json`. No cell is empty and no `<...>` is left.

- [ ] **Step 5: Commit and push**

```bash
cd "$WORK" && git commit -m "docs(evaluation): TKT-11 record the real evaluation results" && git push origin docs/TKT-11-record-rag-eval-baseline
```
Expected: `rag-evals` then reports "not needed" and succeeds, and `sidecar-tests` passes.

### Task 7 [my-first-claude-project]: Hand over

**Files:**
- No repository file. The PR description gets the sections below, and the report repeats them.

- [ ] **Step 1: Draft the follow-up tickets** for the person to create with `/create`

- Always: "Update the Gemini model setting". `application.yml` and `CLAUDE.md` name `gemini-2.5-flash`, shut down on 2026-12-01; choose the model, check `thinking-budget` and `temperature` with it, and record new baselines.
- Only when a baseline is below a gate (D10, AC8): "Fix answer quality below the RAG gate", with both baselines' scores and the failed measures.
- Any defect the runs showed: one ticket each.

- [ ] **Step 2: Add `After the merge` to the PR description**

1. Only when both baselines passed: add a ruleset (Settings, Rules, Rulesets, New branch ruleset) within seven days of the check's last success. Target `main`, enforcement Active, bypass list empty, one rule "Require status checks to pass" with `rag-evals` from GitHub Actions, "Require branches to be up to date" off, every other rule off. It also blocks a direct push of a commit without a passed `rag-evals`.
2. Confirm AC7: `curl -s https://api.github.com/repos/Ashutosh-Jeavio/my-first-claude-project/rules/branches/main` lists `rag-evals`. When a baseline failed, it must not (AC8).
3. Delete the folder `tkt11-eval-run` in your home folder, which holds the keys and the raw results.
4. Revoke the local keys, or keep them on purpose.

Put the folder's full path in the report, not in the PR.

- [ ] **Step 3: Confirm the final state**

`git diff --name-only origin/main...HEAD` in `WORK` lists only files under `docs/`, and `docker ps -a` shows no `tkt11-pgvector`.
