import { useRef } from 'react';
import { ApiError } from '../types/common';

/** Preserve both key and expected revision when a committed response is lost. */
export function useRepairCommand() {
  const last = useRef<{input: string; submission_key: string; revision: number} | null>(null);
  return {
    command(input: unknown, revision: number) {
      const serialized = JSON.stringify(input);
      if (!last.current || last.current.input !== serialized)
        last.current = { input: serialized, submission_key: crypto.randomUUID(), revision };
      return { submission_key: last.current.submission_key, revision: last.current.revision };
    },
    rejected(error: unknown) { if (error instanceof ApiError && error.status === 409) last.current = null; },
    reset() { last.current = null; },
  };
}
