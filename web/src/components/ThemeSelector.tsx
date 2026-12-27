import { useId, type ChangeEvent } from 'react';
import { Label } from '@/components/ui/label';
import { SelectNative } from '@/components/ui/select-native';
import { useI18n } from '../i18n/I18nProvider';
import { useTheme } from '../preferences/ThemeProvider';

/** Sélecteur natif accessible du thème du design system, visible si le catalogue a > 1 thème. */
export function ThemeSelector() {
  const { themes, selectedThemeKey, defaultThemeLabel, setThemeKey } = useTheme();
  const { t } = useI18n();
  const id = useId();

  if (themes.length <= 1) {
    return null;
  }

  const defaultOptionLabel =
    defaultThemeLabel === null
      ? t('settings.designThemeDefaultWithoutLabel')
      : t('settings.designThemeDefault', { label: defaultThemeLabel });

  function handleChange(event: ChangeEvent<HTMLSelectElement>) {
    const value = event.target.value;
    setThemeKey(value === '' ? null : value);
  }

  return (
    <div className="flex items-center gap-2">
      <Label htmlFor={id}>{t('settings.designTheme')}</Label>
      <SelectNative
        id={id}
        className="w-auto"
        value={selectedThemeKey ?? ''}
        onChange={handleChange}
      >
        <option value="">{defaultOptionLabel}</option>
        {themes.map((theme) => (
          <option key={theme.key} value={theme.key}>
            {theme.label}
          </option>
        ))}
      </SelectNative>
    </div>
  );
}
