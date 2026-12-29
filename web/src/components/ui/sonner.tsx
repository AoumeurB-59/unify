import type { CSSProperties } from 'react';
import { Toaster as Sonner, toast, type ToasterProps } from 'sonner';
import { useI18n } from '@/i18n/I18nProvider';
import { isRtl } from '@/i18n/translations';
import { useTheme } from '@/preferences/ThemeProvider';

const TOASTER_STYLE = {
  '--normal-bg': 'var(--color-surface)',
  '--normal-text': 'var(--color-text)',
  '--normal-border': 'var(--color-border)',
  '--success-bg': 'var(--color-success-surface)',
  '--success-text': 'var(--color-success)',
  '--success-border': 'var(--color-success)',
  '--error-bg': 'var(--color-danger-surface)',
  '--error-text': 'var(--color-danger)',
  '--error-border': 'var(--color-danger)',
  '--warning-bg': 'var(--color-warning-surface)',
  '--warning-text': 'var(--color-warning)',
  '--warning-border': 'var(--color-warning)',
  '--info-bg': 'var(--color-info-surface)',
  '--info-text': 'var(--color-info)',
  '--info-border': 'var(--color-info)',
} as unknown as CSSProperties;

function Toaster({ toastOptions, style, ...props }: ToasterProps) {
  const { resolvedTheme } = useTheme();
  const { language, t } = useI18n();

  return (
    <Sonner
      theme={resolvedTheme}
      dir={isRtl(language) ? 'rtl' : 'ltr'}
      containerAriaLabel={t('a11y.notifications')}
      className="toaster group"
      closeButton
      style={{ ...TOASTER_STYLE, ...style }}
      toastOptions={{
        closeButtonAriaLabel: t('a11y.closeNotification'),
        classNames: {
          toast: '!rounded-lg !border !border-border !shadow-lg',
          error: '!border-danger',
          success: '!border-success',
          warning: '!border-warning',
          info: '!border-info',
          actionButton: '!bg-primary !text-primary-foreground',
          cancelButton: '!bg-secondary !text-secondary-foreground',
        },
        ...toastOptions,
      }}
      {...props}
    />
  );
}

export { Toaster, toast };
