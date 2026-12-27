import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AdminApi } from '../core/admin-api';
import { ListItem, ListName, Setting } from '../core/models';
import { messageOf } from '../core/problem';
import { dateTime } from './parts';

type Tab = 'settings' | ListName;

/** True when the typed number can be saved: a whole number inside the range of the setting. */
export function settingValid(s: Pick<Setting, 'min' | 'max'>, typed: string): boolean {
  const n = Number(typed);
  return typed.trim() !== '' && Number.isInteger(n) && n >= s.min && n <= s.max;
}

/** BO-08: the few values staff may tune, and the lists the verification form offers. */
@Component({
  selector: 'bo-settings',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="pg-top"><span class="small">Configuration</span><h1>Settings</h1></header>
    <div class="pg-body">
      <div class="pg-tabs" role="tablist">
        <button type="button" role="tab" class="pg-tab" [attr.aria-selected]="tab() === 'settings'" (click)="choose('settings')">Platform settings</button>
        <button type="button" role="tab" class="pg-tab" [attr.aria-selected]="tab() === 'schools'" (click)="choose('schools')">Schools</button>
        <button type="button" role="tab" class="pg-tab" [attr.aria-selected]="tab() === 'fields'" (click)="choose('fields')">Fields of study</button>
      </div>
      @if (done()) { <div class="alert ok" role="status">{{ done() }}</div> }
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }

      @if (tab() === 'settings') {
        <div class="stack">
          @for (s of settings(); track s.key) {
            <form class="sheet row between" (submit)="save($event, s)">
              <div class="what">
                <label [for]="s.key"><strong>{{ s.description }}</strong></label>
                <span class="small">Allowed {{ s.min }} to {{ s.max }}, default {{ s.defaultValue }}.
                  @if (s.updatedBy) { Last changed by {{ s.updatedBy }}, {{ time(s.updatedAt) }}. }</span>
              </div>
              <div class="row">
                <input [id]="s.key" class="input num" type="number" inputmode="numeric" [min]="s.min" [max]="s.max" step="1"
                       [value]="typed()[s.key] ?? s.value" (input)="type(s.key, $any($event.target).value)" />
                <button type="submit" class="btn btn-primary" [disabled]="busy() || !canSave(s)">Save</button>
              </div>
            </form>
          } @empty { <div class="sheet"><span class="spinner" role="status"></span></div> }
          <p class="small">Other services use a new value within a minute. Every change is written to the activity log.</p>
        </div>
      } @else {
        <div class="stack">
          <form class="sheet row" (submit)="add($event)">
            <label class="field grow"><span>Add to the list</span>
              <input class="input" [value]="newValue()" maxlength="80" placeholder="For example: ISET Gabès"
                     (input)="newValue.set($any($event.target).value)" /></label>
            <button type="submit" class="btn btn-primary" [disabled]="busy() || newValue().trim().length < 2">Add</button>
          </form>
          <div class="sheet pg-table">
            <table>
              <thead><tr><th>Value</th><th>Shown in the form</th><th></th></tr></thead>
              <tbody>
                @for (item of items(); track item.id) {
                  <tr>
                    <td><input class="input" [value]="item.value" maxlength="80" [attr.aria-label]="'Name of ' + item.value"
                               (change)="rename(item, $any($event.target).value)" /></td>
                    <td><span class="tag" [class]="item.active ? 'tag ok' : 'tag'">{{ item.active ? 'Yes' : 'Hidden' }}</span></td>
                    <td><button type="button" class="btn" [disabled]="busy()" (click)="toggle(item)">{{ item.active ? 'Hide' : 'Show again' }}</button></td>
                  </tr>
                } @empty { <tr><td colspan="3" class="empty">Nothing yet.</td></tr> }
              </tbody>
            </table>
          </div>
          <p class="small">A hidden value no longer appears in the form; people who already chose it keep it. Students can still type another value.</p>
        </div>
      }
    </div>
  `,
  styles: `
    .between { justify-content: space-between; }
    .what { display: grid; gap: 2px; max-width: 560px; }
    .num { width: 110px; }
    .grow { flex: 1; min-width: 220px; }
  `,
})
export class Settings implements OnInit {
  private readonly api = inject(AdminApi);
  protected readonly tab = signal<Tab>('settings');
  protected readonly settings = signal<Setting[]>([]);
  protected readonly typed = signal<Record<string, string>>({});
  protected readonly items = signal<ListItem[]>([]);
  protected readonly newValue = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly done = signal('');
  protected readonly time = dateTime;

  async ngOnInit(): Promise<void> {
    await this.run(async () => this.settings.set(await firstValueFrom(this.api.settings())));
  }

  protected async choose(tab: Tab): Promise<void> {
    this.tab.set(tab);
    this.done.set('');
    this.error.set('');
    if (tab === 'settings') {
      await this.run(async () => this.settings.set(await firstValueFrom(this.api.settings())));
    } else {
      await this.run(async () => this.items.set(await firstValueFrom(this.api.listItems(tab))));
    }
  }

  protected type(key: string, value: string): void {
    this.typed.update((t) => ({ ...t, [key]: value }));
  }

  protected canSave(s: Setting): boolean {
    const text = this.typed()[s.key];
    return text !== undefined && text !== String(s.value) && settingValid(s, text);
  }

  protected save(event: Event, s: Setting): Promise<void> {
    event.preventDefault();
    return this.run(async () => {
      const saved = await firstValueFrom(this.api.changeSetting(s.key, Number(this.typed()[s.key])));
      this.settings.update((list) => list.map((x) => (x.key === s.key ? saved : x)));
      this.typed.update((t) => Object.fromEntries(Object.entries(t).filter(([key]) => key !== s.key)));
      this.done.set('Saved. It is in the activity log.');
    });
  }

  protected add(event: Event): Promise<void> {
    event.preventDefault();
    const list = this.tab() as ListName;
    return this.run(async () => {
      await firstValueFrom(this.api.addListItem(list, this.newValue().trim()));
      this.newValue.set('');
      this.items.set(await firstValueFrom(this.api.listItems(list)));
      this.done.set('Added.');
    });
  }

  protected toggle(item: ListItem): Promise<void> {
    return this.change(item, { active: !item.active });
  }

  protected rename(item: ListItem, value: string): Promise<void> {
    return value.trim() === item.value ? Promise.resolve() : this.change(item, { value: value.trim() });
  }

  private change(item: ListItem, change: { value?: string; active?: boolean }): Promise<void> {
    const list = this.tab() as ListName;
    return this.run(async () => {
      await firstValueFrom(this.api.changeListItem(list, item.id, change));
      this.items.set(await firstValueFrom(this.api.listItems(list)));
      this.done.set('Saved.');
    });
  }

  private async run(action: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    this.done.set('');
    try {
      await action();
    } catch (e) {
      this.error.set(messageOf(e));
      // a refused rename leaves the field showing what was typed: reload what is stored
      if (this.tab() !== 'settings') this.items.set(await firstValueFrom(this.api.listItems(this.tab() as ListName)).catch(() => this.items()));
    } finally {
      this.busy.set(false);
    }
  }
}
