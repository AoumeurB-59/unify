import { useI18n } from '../i18n/I18nProvider';
import { useTheme } from '../preferences/ThemeProvider';

export function ThemeToggle() {
  const { resolvedTheme, toggleTheme } = useTheme();
  const { t } = useI18n();
  const label = resolvedTheme === 'dark' ? t('settings.themeToLight') : t('settings.themeToDark');

  return (
    <button type="button" className="button button-secondary" onClick={toggleTheme}>
      {label}
    </button>
  );
}
