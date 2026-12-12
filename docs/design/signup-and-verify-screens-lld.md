# Sign-up and Email Verification Screens: Low-Level Design

- **Read first:** [`signup-and-verify-screens-hld.md`](signup-and-verify-screens-hld.md).
- **Status:** design before code. File names are proposals and may move during the PR; update this file if they do.

## 1. Files

| File | Purpose |
| --- | --- |
| `frontend/src/features/auth-pages/SignUpPage.tsx` | Form (React Hook Form with a Zod schema), result states |
| `frontend/src/features/auth-pages/signUpSchema.ts` | Zod schema: email non-empty and at most 1000 characters; password 12 to 128 |
| `frontend/src/features/auth-pages/VerifyEmailPage.tsx` | Reads the token, calls the API once, shows the result |
| `frontend/src/components/ui/input.tsx`, `label.tsx` | shadcn-style form parts, tokens only |
| `frontend/src/components/FormField.tsx` | Label, input, hint and error wired with `aria-describedby` and `aria-invalid` |
| `frontend/src/app/AppRoutes.tsx` | Adds `/sign-up` and `/verify-email` |
| `frontend/e2e/sign-up.spec.ts` | E2E for both screens |

All auth-token, refresh and route-guard code stays in `frontend/src/auth/`. These two screens use no token, so they live outside it.

## 2. API use

Types come from `schema.d.ts` (generated, never hand-written).

| Call | Request | Results used |
| --- | --- | --- |
| `POST /api/auth/register` | `{ email, password }` | 202 success. 400 with `errors[]` (fields `email`, `password`). 503 `SERVICE_BUSY`. |
| `POST /api/auth/verify-email` | `{ token }` | 204 success. 400 `INVALID_TOKEN`. |

Both are React Query mutations with no retry. Errors go through `applyProblem` and `toUserMessage` (merged in #15).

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
- The Done state is identical regardless of the server's private reasoning (QuietLogin intent).

## 4. Verify behaviour

- The token comes from the `token` query parameter. After reading it the page replaces the URL with `/verify-email`, so the code is not kept in history or sent in a Referer header.
- A ref guards against React StrictMode running the effect twice, which would use the code twice and show a false failure.
- A missing or empty token skips the call and shows the invalid-link state.
- Tokens longer than 1000 characters are treated as invalid without sending.
- 400 `INVALID_TOKEN` shows "This link is invalid or has expired." Other failures show `toUserMessage` and a retry button.

## 5. Tests

Crucial tests (ADR-0020):

- Schema: empty, 11 and 12 and 128 and 129 character passwords, 1001-character email.
- Sign-up: successful flow shows the same screen; server field errors land on fields; double submit sends once; failure shows a reference; keyboard-only completion.
- Verify: success, `INVALID_TOKEN`, missing token, long token, StrictMode single call, token removed from the URL.
- E2E: sign-up through the real API for the form path; verify with a mocked 204 and 400 (the email link cannot be read in CI).

Non-crucial (visual variants of the form parts) go to `docs/backlog.md`.

## 6. Accessibility

Labels on every field, visible focus, `role="alert"` on errors, focus moves to the first invalid field on a failed submit, and the heading receives focus on the Done and verify result states.

## 7. Open questions

- Where the E2E gets a real verification code: Mailpit's web API is available locally, but CI may not run it. Until decided, verify E2E uses mocks.
