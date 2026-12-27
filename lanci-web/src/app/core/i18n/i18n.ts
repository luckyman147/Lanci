import { Injectable, signal } from '@angular/core';
import { ar } from './ar';
import { en } from './en';
import { Dictionary, fr } from './fr';

export type Lang = 'fr' | 'en' | 'ar';
const DICTIONARIES: Record<Lang, Dictionary> = { fr, en, ar };
const STORAGE_KEY = 'lanci.lang';

/** Language state. Reading `lang()` inside `t()` makes every template update when it changes. */
@Injectable({ providedIn: 'root' })
export class I18n {
  readonly lang = signal<Lang>(this.initial());

  constructor() {
    this.apply(this.lang());
  }

  /** Translate a key; `{name}` placeholders are replaced from `params`. */
  readonly t = (key: keyof Dictionary, params: Record<string, string | number> = {}): string => {
    const text = DICTIONARIES[this.lang()][key];
    return text.replace(/\{(\w+)\}/g, (_, name: string) => String(params[name] ?? `{${name}}`));
  };

  /** True when the dictionary has this key; used for keys built from an API code. */
  has(key: string): key is keyof Dictionary {
    return key in fr;
  }

  set(lang: Lang): void {
    this.lang.set(lang);
    this.apply(lang);
    try {
      localStorage.setItem(STORAGE_KEY, lang);
    } catch {
      // storage can be blocked (private window); the choice then lasts until reload
    }
  }

  private apply(lang: Lang): void {
    document.documentElement.lang = lang;
    document.documentElement.dir = lang === 'ar' ? 'rtl' : 'ltr';
  }

  private initial(): Lang {
    try {
      const stored = localStorage.getItem(STORAGE_KEY);
      if (stored === 'fr' || stored === 'en' || stored === 'ar') {
        return stored;
      }
    } catch {
      // ignore: fall back to the browser language
    }
    const browser = navigator.language.slice(0, 2);
    return browser === 'en' || browser === 'ar' ? browser : 'fr';
  }
}
