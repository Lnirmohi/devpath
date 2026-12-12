import { Loader2 } from 'lucide-react'

export function Loading({ label = 'Loading' }: { label?: string }) {
  return (
    <div role="status" className="text-muted-foreground flex items-center gap-2 py-8">
      <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden />
      <span>{label}…</span>
    </div>
  )
}

/** For failures shown above a form or in place of content. Announced to screen readers. */
export function ErrorMessage({ message }: { message: string }) {
  return (
    <p role="alert" className="text-destructive text-sm">
      {message}
    </p>
  )
}
