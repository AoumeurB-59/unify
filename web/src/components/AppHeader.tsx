import { BrandGlyph } from './BrandGlyph';
import { LanguageSwitcher } from './LanguageSwitcher';
import { ThemeSelector } from './ThemeSelector';
import { ThemeToggle } from './ThemeToggle';

export function AppHeader() {
  return (
    <header data-slot="app-header" className="border-b border-border bg-card">
      <div className="mx-auto flex max-w-5xl flex-wrap items-center gap-3 px-4 py-3 md:px-6">
        <div className="flex items-center gap-2">
          <BrandGlyph />
          <h1 className="m-0 text-xl leading-tight text-primary">Unify</h1>
        </div>
        <div className="ms-auto flex flex-wrap items-center gap-2">
          <LanguageSwitcher />
          <ThemeSelector />
          <ThemeToggle />
        </div>
      </div>
    </header>
  );
}
