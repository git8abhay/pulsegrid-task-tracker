import { AppShell } from '../components/layout/AppShell';

export function PlaceholderPage({
  title,
  subtitle,
  description,
}: {
  title: string;
  subtitle?: string;
  description: string;
}) {
  return (
    <AppShell title={title} subtitle={subtitle}>
      <div className="rounded-lg border border-slate-200 bg-white p-6">
        <h2 className="text-sm font-semibold text-slate-900">{title}</h2>
        <p className="text-xs text-slate-500 mt-1">{description}</p>
      </div>
    </AppShell>
  );
}
