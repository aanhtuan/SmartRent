import { ReactNode } from 'react';
export function PageHeader({ title, description, actions }: { title: string; description?: string; actions?: ReactNode }) {
  return <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-start"><div className="min-w-0"><h1 className="page-heading">{title}</h1>{description && <p className="page-description">{description}</p>}</div>{actions && <div className="flex shrink-0 flex-wrap items-center gap-2">{actions}</div>}</div>;
}
