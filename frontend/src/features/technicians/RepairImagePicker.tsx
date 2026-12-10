import { useId } from 'react';
import { ImagePlus } from 'lucide-react';

export function RepairImagePicker({ label, buttonLabel, helperText, multiple = false, disabled, onSelect }: {
  label: string; buttonLabel: string; helperText?: string; multiple?: boolean;
  disabled: boolean; onSelect: (files: FileList | null) => void;
}) {
  const id = useId();
  return <div className="space-y-2">
    <p id={`${id}-label`} className="text-sm font-medium text-ink-secondary">{label}</p>
    <label className={`relative inline-flex min-h-11 items-center gap-2 rounded-control border border-border bg-surface px-4 py-2 text-sm font-medium text-ink focus-within:ring-2 focus-within:ring-primary focus-within:ring-offset-2 ${disabled ? 'cursor-default opacity-50' : 'cursor-pointer hover:bg-surface-subtle'}`}>
      <ImagePlus className="h-4 w-4" aria-hidden="true" /><span>{buttonLabel}</span>
      <input type="file" className="sr-only" aria-labelledby={`${id}-label`} aria-describedby={helperText ? `${id}-hint` : undefined} accept="image/jpeg,image/png,image/webp,image/gif" multiple={multiple} disabled={disabled} onChange={e => { onSelect(e.target.files); e.target.value = ''; }} />
    </label>
    {helperText && <p id={`${id}-hint`} className="max-w-prose text-xs leading-relaxed text-ink-secondary">{helperText}</p>}
  </div>;
}
