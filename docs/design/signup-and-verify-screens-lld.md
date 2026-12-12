# Sign-up and Email Verification Screens: Low-Level Design

- **Read first:** [`signup-and-verify-screens-hld.md`](signup-and-verify-screens-hld.md).
- **Status:** design before code. File names are proposals and may move during the PR; update this file if they do.

## 1. Files

| File | Purpose |
| --- | --- |
| `frontend/src/features/auth-pages/SignUpPage.tsx` | Form (React Hook Form with a Zod schema), result states |
| `frontend/src/features/auth-pages/signUpSchema.ts` | Zod schema: email non-empty and at most 1000 characters; password 12 to 128 |
| `frontend/src/features/auth-pages/VerifyEmailPage.tsx` | Reads the token, calls the API once, shows the result |
| `frontend/src/components/ui/input.tsx` | shadcn-style input, tokens only |
| `frontend/src/components/FormField.tsx` | Label (a plain `<label>`), input, hint and error wired with `aria-describedby` and `aria-invalid` |
| `frontend/src/app/AppRoutes.tsx` | Adds `/sign-up` and `/verify-email` |
| `frontend/e2e/sign-up.spec.ts` | E2E for both screens |

All auth-token, refresh and route-guard code stays in `frontend/src/auth/`. These two screens use no token, so they live outside it.

## 2. API use

Success types come from `schema.d.ts` (generated, never hand-written). The contract documents only the success responses (202 and 204); the 400 `errors[]`, 400 `INVALID_TOKEN` and 503 `SERVICE_BUSY` responses are real (`AuthController`, `ApiExceptionHandler`) but missing from `openapi.json`. Their shape is read through `src/api/problem.ts`. Adding them to the contract is a backend PR and the architect's decision.

| Call | Request | Results used |
| --- | --- | --- |
| `POST /api/auth/register` | `{ email, password }` | 202 success. 400 with `errors[]` (fields `email`, `password`). 503 `SERVICE_BUSY` (with `Retry-After`): shown in the banner as "The service is busy. Please try again in a moment." |
| `POST /api/auth/verify-email` | `{ token }` | 204 success. 400 `INVALID_TOKEN`. |

Both are React Query mutations with no retry. Success is decided by the HTTP status, not by `error` being set, because a gateway error can have an empty body. Errors go through `applyProblem` and `toUserMessage` (merged in #15).

## 3. Sign-up behaviour

```mermaid
stateDiagram-v2
    [*] --> Editing
    Editing --> Submitting: valid
    Editing --> Editing: client error shown
    Submitting --> Done: 202
    Submitting --> Editing: 400 field errors or banner
    Done --> [*]
```

- The email is trimmed. The password is sent exactly as typed.
- The password field shows a hint ("At least 12 characters") before any error.
- Submitting is blocked while pending.
- Done text: "Check your email. Nothing arrived? Check spam, or wait 5 minutes and sign up again with the same details." (the server sends at most one email per kind per account every 5 minutes).
- The Done state is identical regardless of the server's private reasoning ([ADR-0014](../adr/0014-identity-endpoints.md)).

## 4. Verify behaviour

- The token comes from the `token` query parameter. After reading it the page replaces the URL with `/verify-email`, so the code is not kept in history or sent in a Referer header.
- A ref guards against React StrictMode running the effect twice, which would use the code twice and show a false failure.
- A missing or empty token skips the call and shows the invalid-link state.
- Tokens longer than 1000 characters are treated as invalid without sending.
- The token is kept in component state (a ref), not the URL, so a retry works without it. A reload loses it and shows the invalid-link state, which is accepted.
- 400 `INVALID_TOKEN` shows "This link is invalid or has expired." Other failures show `toUserMessage` and a retry button. Retry is offered only when the request never got a response (network failure or 5xx). If the server consumed the token but the reply was lost, the retry shows the invalid-link message; the page then adds "If you already confirmed your email, sign in."

## 5. Tests

Crucial tests ([ADR-0020: frontend mocking and test scope](../adr/0020-frontend-mocking-and-test-scope.md)):

- Schema: empty, 11 and 12 and 128 and 129 character passwords, 1001-character email.
- Sign-up: successful flow shows the same screen; server field errors land on fields; double submit sends once; failure shows a reference; keyboard-only completion.
- Verify: network failure then retry; success, `INVALID_TOKEN`, missing token, long token, StrictMode single call, token removed from the URL.
- E2E: the preview server has no backend, so sign-up answers `register` with a mocked 202 (a real-API case waits for CI to run the backend); verify with a mocked 204 and 400 (the email link cannot be read in CI).

Non-crucial (visual variants of the form parts) go to `docs/backlog.md`.

## 6. Accessibility

Labels on every field, visible focus, `role="alert"` on errors, focus moves to the first invalid field on a failed submit, and the heading receives focus on the Done and verify result states.

## 7. PR split

If one PR for both screens plus E2E exceeds about 400 lines, split: `FE - Sign-up screen` (with shared form parts), then `FE - Email verification screen`.

## 8. Open questions

- Where the E2E gets a real verification code: Mailpit's web API is available locally, but CI may not run it. Until decided, verify E2E uses mocks.
