import React, { useEffect, useId, useRef } from 'react';
import { createPortal } from 'react-dom';
import { cn } from '../../utils/cn';
import { X } from 'lucide-react';
export interface DialogProps {
  isOpen: boolean; onClose: () => void; title?: string; description?: string;
  children: React.ReactNode; className?: string; maxWidth?: 'sm'|'md'|'lg'|'xl'|'2xl';
}
export const Dialog: React.FC<DialogProps> = ({isOpen,onClose,title,description,children,className,maxWidth='md'}) => {
  const box=useRef<HTMLDivElement>(null);
  const close=useRef(onClose); close.current=onClose;
  const id=useId();
  useEffect(() => {
    if (!isOpen) return;
    const previous=document.activeElement as HTMLElement|null;
    const overflow=document.body.style.overflow;
    document.body.style.overflow='hidden';
    const focusables=() => Array.from(box.current?.querySelectorAll<HTMLElement>('button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), a[href], [tabindex="0"]') ?? []).filter(el=>!el.hidden && el.getAttribute('aria-hidden')!=='true');
    (box.current?.querySelector<HTMLElement>('[autofocus]') ?? focusables()[0] ?? box.current)?.focus();
    const handle=(e:KeyboardEvent) => {
      if(e.key==='Escape') { e.preventDefault();close.current(); }
      if(e.key==='Tab') {
        const nodes=focusables(),first=nodes[0],last=nodes[nodes.length-1];
        if(!first) { e.preventDefault();box.current?.focus(); }
        else if(e.shiftKey && (document.activeElement===first || document.activeElement===box.current)) { e.preventDefault();last.focus(); }
        else if(!e.shiftKey && document.activeElement===last) { e.preventDefault();first.focus(); }
      }
    };
    document.addEventListener('keydown',handle);
    return () => { document.removeEventListener('keydown',handle);document.body.style.overflow=overflow;previous?.focus(); };
  },[isOpen]);
  if(!isOpen) return null;
  const widths={sm:'max-w-sm',md:'max-w-md',lg:'max-w-lg',xl:'max-w-xl','2xl':'max-w-2xl'};
  return createPortal(<div className="fixed inset-0 z-[60] flex items-center justify-center p-3 sm:p-6">
    <div className="absolute inset-0 bg-ink/50" onClick={onClose} aria-hidden="true" />
    <div ref={box} role="dialog" aria-modal="true" aria-labelledby={title ? `${id}-title` : undefined} aria-describedby={description ? `${id}-description` : undefined} tabIndex={-1} className={cn('relative w-full max-h-[calc(100dvh-2rem)] overflow-y-auto rounded-panel bg-surface p-5 sm:p-7 shadow-elevated',widths[maxWidth],className)}>
      <button type="button" onClick={onClose} className="absolute right-3 top-3 inline-flex h-11 w-11 items-center justify-center rounded-control text-ink-secondary hover:bg-surface-subtle" aria-label="Đóng"><X className="h-5 w-5" /></button>
      {title && <div className="mb-6 pr-10"><h2 id={`${id}-title`} className="text-xl font-semibold text-ink">{title}</h2>{description && <p id={`${id}-description`} className="mt-2 text-sm text-ink-secondary leading-relaxed">{description}</p>}</div>}
      {children}
    </div>
  </div>,document.body);
};
