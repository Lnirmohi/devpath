# TabSafe: two tabs refresh at once and the user is logged out

- **Status:** server half fixed in Slice 1 step 2b. The browser half (Web Locks, BroadcastChannel) arrives with the frontend PR.
- **Design:** [ADR-0029](../adr/0029-refresh-rotation-grace-and-logout.md), [refresh-and-logout-lld.md](../design/refresh-and-logout-lld.md)
- **Test:** `RefreshIT.twoTabsRefreshingAtOnceStaySignedIn` (six parallel refreshes with one token, five rounds), `aSecondUseInsideTheGraceWindow...`, `aUsedTokenAfterTheGraceWindowRevokesTheWholeSession`

## The bug most apps ship

Refresh tokens rotate: each use returns a new token and retires the old one. A retired token shown again is treated as theft and ends the session. Two browser tabs that wake up together both send the same old token. The first rotates it; the second looks like a replay, so the server revokes the session and the user is logged out for doing nothing wrong.

## How it showed up

Before this fix there was no refresh endpoint, so the bug was a design risk, not a reported one. The parallel-refresh test (six requests with one token, five rounds) was written as the failure case: with a plain "used once, reject the second" rule it would revoke the session on the second request.

## The fix (server)

- The token is claimed with one conditional update (`used_at` set only where it is still null), after locking the session row. Exactly one concurrent request wins and rotates.
- A request with a token that was used less than 10 seconds ago gets a fresh access token and no new refresh token, so the second tab is not logged out and no second refresh token exists.
- A used token shown after the window revokes the session and the whole family. This is still the theft signal.
- Refresh and logout lock the same session row, so a logout cannot slip between a claim and the new token being written.

## What it costs

A stolen token replayed inside the 10-second window gets a 10-minute access token, and so does every further replay inside the window. A lost response (the new cookie never reaches the browser) looks like a replay afterwards and ends the session; the architect decides how to treat that (ADR-0029, "Needs the architect").

## Checked by mutation

With the `used_at is null` condition and the session lock both removed from `RefreshStore`, four tests failed: the parallel refresh test, the grace test, the reuse test and the logout race test. The two mutations were not run separately, so this does not show that each one matters alone.

## Still to do (browser half)

One tab refreshes under a Web Lock and shares the result over a BroadcastChannel, so tabs rarely send the same token at once. The server window is the safety net for the cases that slip through.
