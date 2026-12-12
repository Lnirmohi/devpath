import { Link } from 'react-router'
import { Button } from '@/components/ui/button'

export function HomePage() {
  return (
    <>
      <h1 className="text-2xl font-semibold">DevPath</h1>
      <p className="text-muted-foreground mt-2 mb-6">Take a side project from idea to release.</p>
      <Button asChild>
        <Link to="/sign-up">Create an account</Link>
      </Button>
    </>
  )
}
