import type { ChangeEvent } from 'react';
import { useI18n } from '../i18n/I18nProvider';
import { LANGUAGES, LANGUAGE_LABELS } from '../i18n/translations';

export function LanguageSwitcher() {
  const { language, setLanguage, t } = useI18n();

  function handleChange(event: ChangeEvent<HTMLSelectElement>) {
    setLanguage(event.target.value === 'ar' ? 'ar' : 'fr');
  }

  return (
    <div className="field-inline">
      <label htmlFor="language-select">{t('settings.language')}</label>
      <select id="language-select" value={language} onChange={handleChange}>
        {LANGUAGES.map((code) => (
          <option key={code} value={code}>
            {LANGUAGE_LABELS[code]}
          </option>
        ))}
      </select>
    </div>
  );
}
