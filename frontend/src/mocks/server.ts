import { setupServer } from 'msw/node'

/** Handlers are added per test. Only endpoints in docs/api/openapi.json may be mocked (ADR-0020). */
export const server = setupServer()
