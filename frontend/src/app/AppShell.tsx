import { Link, Outlet } from 'react-router'

export function AppShell() {
  return (
    <>
      <a
        href="#main"
        className="bg-background focus:outline-ring sr-only focus:not-sr-only focus:absolute focus:m-2 focus:p-2 focus:outline-2"
      >
        Skip to content
      </a>
      <header className="border-border border-b">
        <nav aria-label="Main" className="mx-auto flex max-w-5xl items-center px-6 py-3">
          <Link to="/" className="focus-visible:outline-ring font-semibold focus-visible:outline-2">
            DevPath
          </Link>
        </nav>
      </header>
      <main id="main" tabIndex={-1} className="mx-auto max-w-3xl px-6 py-16">
        <Outlet />
      </main>
    </>
  )
}
