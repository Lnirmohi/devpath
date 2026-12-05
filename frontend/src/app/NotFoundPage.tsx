import { Link } from 'react-router'
import { Button } from '@/components/ui/button'

export function NotFoundPage() {
  return (
    <>
      <h1 className="text-2xl font-semibold">Page not found</h1>
      <p className="text-muted-foreground mt-2 mb-6">
        Check the address, or start again from home.
      </p>
      <Button asChild>
        <Link to="/">Go to home</Link>
      </Button>
    </>
  )
}
