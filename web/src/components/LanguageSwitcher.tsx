import type { ChangeEvent } from 'react';
import { Label } from '@/components/ui/label';
import { SelectNative } from '@/components/ui/select-native';
import { useI18n } from '../i18n/I18nProvider';
import { LANGUAGES, LANGUAGE_LABELS, isLanguage } from '../i18n/translations';

export function LanguageSwitcher() {
  const { language, setLanguage, t } = useI18n();

  function handleChange(event: ChangeEvent<HTMLSelectElement>) {
    const value = event.target.value;
    setLanguage(isLanguage(value) ? value : 'fr');
  }

  return (
    <div className="flex items-center gap-2">
      <Label htmlFor="language-select">{t('settings.language')}</Label>
      <SelectNative
        id="language-select"
        className="w-auto"
        value={language}
        onChange={handleChange}
      >
        {LANGUAGES.map((code) => (
          <option key={code} value={code}>
            {LANGUAGE_LABELS[code]}
          </option>
        ))}
      </SelectNative>
    </div>
  );
}
