# LLM Demo Configuration (Zhipu GLM)

The application calls an OpenAI-compatible `POST {LLM_BASE_URL}/chat/completions` through `AiClient`.
Keep the key only in the local `config.properties` or environment variables: **never commit it, include it in the ZIP, or show it in screenshots.**

After the 2026-11-12 fixes, short is the default description style and a stricter facts-only prompt is used. The suggestion window warns: **AI text may contain unsupported details. Verify every sentence before applying.** Edit unsupported claims before Apply. A stronger prompt is not a guarantee of factual accuracy.

The 2026-11-15 update gives short / medium / detailed explicit English word targets of about **10 / 30 / 60**, with maximums **12 / 35 / 70**. Sparse facts may use fewer words. Overlong replies are rejected without truncation or an automatic retry; the draft remains editable. See [the budget rules](admin-review-and-ai-lengths.md).

The corrected client is covered by 65 offline test cases for provider errors, malformed output, timeout, configuration and sentiment normalization. The fix verification made **zero new real-provider requests**; the historical six-request result remains separate integration evidence. See [bug-fix-notes.md](bug-fix-notes.md) and [test-results.md](test-results.md).

## 1. Working configuration

```properties
LLM_BASE_URL=https://open.bigmodel.cn/api/paas/v4
LLM_API_KEY=your-zhipu-api-key
LLM_MODEL=glm-4.5-flash
```

Notes:

- `LLM_BASE_URL` must not include `/chat/completions`; the application appends it.
- Environment variables take precedence over `config.properties`:
  ```powershell
  $env:LLM_BASE_URL="https://open.bigmodel.cn/api/paas/v4"
  $env:LLM_API_KEY="..."
  $env:LLM_MODEL="glm-4.5-flash"
  ```
- `config.properties` is already ignored. Run `git status` before committing to confirm it is absent.

## 2. Model choice and HTTP 429

- `glm-4.7-flash`: on 2026-11-08 returned **HTTP 429 / code 1305 "model is currently overloaded"**; this is not a key error. Retry later or use another model.
- `glm-4.5-flash`: returned **HTTP 200** on the same date and is suitable for the demo. Example result:
  > Used calculus textbook in good condition with minimal highlighting and all pages intact.
- Set `LLM_MODEL=glm-4.5-flash` for the demo; switch back to 4.7 if it becomes available.

## 3. Verify the call

From the project root (reads `config.properties`):

```powershell
.\mvnw.cmd -q -DskipTests compile
# Call com.hkust.marketplace.AiClient#generate from the IDE or a temporary main class
```

Or in the app:

1. Seller → Create listing;
2. Fill in item name/category/condition;
3. Click **Generate AI suggestion**;
4. On success, an editable suggestion window appears; click **Apply to description**.

## 4. Failure handling

| Symptom | Action |
|---|---|
| 429 / 1305 | Switch to `glm-4.5-flash`, or retry after 1–2 minutes; if it still fails, write the description manually and continue |
| HTTP 401/403 | Invalid or expired key; generate a new one |
| Timeout | Check the network; free models can be slow |
| Invalid response | Retry; never overwrite the original draft with an unusable result |
| No key | The button reports "AI is not configured"; all other features remain available |

## 5. Security

- Do not screenshot `config.properties`; show only the suggestion window and the generated result.
- Close terminals that might display the key before recording.
- Rotate or delete the key in the Zhipu console after the demo.
- Never put the key in `README`, `docs/`, tests or Java source.
