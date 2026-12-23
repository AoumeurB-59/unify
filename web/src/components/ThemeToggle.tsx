import { buttonVariants } from '@/components/ui/button';
import { useI18n } from '../i18n/I18nProvider';
import { useTheme } from '../preferences/ThemeProvider';

export function ThemeToggle() {
  const { preference, resolvedTheme, setPreference, toggleTheme } = useTheme();
  const { t } = useI18n();
  const label = resolvedTheme === 'dark' ? t('settings.themeToLight') : t('settings.themeToDark');

  return (
    <>
      <button
        type="button"
        className={buttonVariants({ variant: 'secondary' })}
        onClick={toggleTheme}
      >
        {label}
      </button>
      {preference !== 'system' && (
        <button
          type="button"
          className={buttonVariants({ variant: 'secondary' })}
          onClick={() => {
            setPreference('system');
          }}
        >
          {t('settings.themeFollowSystem')}
        </button>
      )}
    </>
  );
}
