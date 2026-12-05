import React from 'react';
import { cn } from '../../utils/cn';
import { Loader2 } from 'lucide-react';

export interface ButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: 'primary' | 'secondary' | 'outline' | 'ghost' | 'danger' | 'accent';
  size?: 'sm' | 'md' | 'lg';
  isLoading?: boolean;
  leftIcon?: React.ReactNode;
  rightIcon?: React.ReactNode;
}

export const Button = React.forwardRef<HTMLButtonElement, ButtonProps>(
  (
    {
      className,
      variant = 'primary',
      size = 'md',
      isLoading = false,
      disabled,
      leftIcon,
      rightIcon,
      children,
      ...props
    },
    ref
  ) => {
    const baseStyles =
      'inline-flex items-center justify-center font-medium transition-colors duration-150 rounded-control focus:outline-none focus-visible:ring-2 focus-visible:ring-offset-2  disabled:opacity-50 disabled:pointer-events-none disabled:active:scale-100 cursor-pointer select-none';

    const variants = {
      primary:
        'border border-primary bg-primary-action text-primary-on-action hover:bg-primary-action-hover active:bg-primary-action-active focus-visible:ring-primary',
      secondary:
        'bg-primary-soft text-primary-active hover:bg-primary-soft/80 focus-visible:ring-primary/30',
      outline:
        'border border-border bg-surface text-ink hover:bg-surface-subtle hover:border-ink-muted/30 focus-visible:ring-primary/30',
      ghost:
        'bg-transparent text-ink-secondary hover:text-ink hover:bg-surface-subtle focus-visible:ring-primary/20',
      danger:
        'bg-status-error text-white hover:bg-status-error/90 active:bg-red-700 focus-visible:ring-status-error/40',
      accent:
        'bg-accent text-white hover:bg-accent-hover focus-visible:ring-accent/40',
    };

    const sizes = {
      sm: 'text-sm px-3 py-2 min-h-10 gap-1.5',
      md: 'text-sm px-4 py-2 min-h-11 gap-2',
      lg: 'text-base px-6 py-2.5 h-12 gap-2.5',
    };

    return (
      <button
        ref={ref}
        aria-busy={isLoading || undefined}
        disabled={disabled || isLoading}
        className={cn(baseStyles, variants[variant], sizes[size], className)}
        {...props}
      >
        {isLoading && <Loader2 className="w-4 h-4 animate-spin text-current" />}
        {!isLoading && leftIcon && <span className="inline-flex shrink-0">{leftIcon}</span>}
        <span>{children}</span>
        {!isLoading && rightIcon && <span className="inline-flex shrink-0">{rightIcon}</span>}
      </button>
    );
  }
);

Button.displayName = 'Button';
