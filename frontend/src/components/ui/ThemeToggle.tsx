import { Moon, Sun } from 'lucide-react';
import { useTheme } from '../../context/ThemeContext';

interface ThemeToggleProps {
  showLabel?: boolean;
  className?: string;
}

export function ThemeToggle({ showLabel = false, className = '' }: ThemeToggleProps) {
  const { isDark, toggleTheme } = useTheme();

  return (
    <button
      type="button"
      onClick={toggleTheme}
      aria-label={isDark ? 'Switch to warm light mode' : 'Switch to soft dark mode'}
      title={isDark ? 'Switch to Warm Light mode' : 'Switch to Soft Dark mode'}
      className={`inline-flex items-center justify-center gap-1.5 rounded-lg border border-line bg-surface px-2.5 py-1.5 text-xs font-medium text-ink-secondary shadow-card transition-all duration-150 hover:border-line-strong hover:bg-surface-hover hover:text-ink focus:outline-none focus:ring-2 focus:ring-accent/40 ${className}`}
    >
      {isDark ? (
        <Sun className="h-3.5 w-3.5 text-amber-400 transition-transform duration-200" />
      ) : (
        <Moon className="h-3.5 w-3.5 text-amber-700 transition-transform duration-200" />
      )}
      {showLabel && (
        <span className="hidden sm:inline">{isDark ? 'Light' : 'Dark'}</span>
      )}
    </button>
  );
}
