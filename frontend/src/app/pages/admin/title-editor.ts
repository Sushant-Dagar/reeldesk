import { Component, OnInit, inject, input, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { catchError, of } from 'rxjs';
import { AdminService } from '../../core/admin.service';
import { describeError } from '../../core/api-error';
import { CatalogService } from '../../core/catalog.service';
import { MATURITY_RATINGS, TitleDetail, TitleRequest, TitleType } from '../../core/models';
import { DurationPipe } from '../../shared/duration.pipe';

@Component({
  selector: 'app-title-editor',
  imports: [ReactiveFormsModule, RouterLink, DurationPipe],
  template: `
    <a routerLink="/admin/titles" class="small">← All titles</a>
    <div class="d-flex align-items-center gap-2 my-3">
      <h1 class="h3 me-auto mb-0">{{ current() ? current()!.name : 'New title' }}</h1>
      @if (current(); as t) {
        <span class="badge" [class.text-bg-success]="t.status === 'PUBLISHED'" [class.text-bg-secondary]="t.status !== 'PUBLISHED'">{{ t.status }}</span>
        @if (t.status === 'PUBLISHED') {
          <button class="btn btn-outline-secondary" (click)="unpublish()" [disabled]="busy()">Unpublish</button>
        } @else {
          <button class="btn btn-success" (click)="publish()" [disabled]="busy()">Publish</button>
        }
      }
    </div>

    @if (message(); as m) {
      <div class="alert" [class.alert-danger]="m.kind === 'error'" [class.alert-success]="m.kind === 'ok'">{{ m.text }}</div>
    }

    <form [formGroup]="form" (ngSubmit)="save()" class="row g-3 mb-5" novalidate>
      <div class="col-md-8">
        <label class="form-label" for="name">Name</label>
        <input id="name" class="form-control" formControlName="name"
               [class.is-invalid]="form.controls.name.touched && form.controls.name.invalid" />
        <div class="invalid-feedback">Name is required.</div>
      </div>
      <div class="col-md-4">
        <label class="form-label" for="type">Type</label>
        <select id="type" class="form-select" formControlName="type">
          <option value="MOVIE">Movie</option>
          <option value="SERIES">Series</option>
        </select>
      </div>
      <div class="col-12">
        <label class="form-label" for="description">Description</label>
        <textarea id="description" class="form-control" rows="3" formControlName="description"></textarea>
      </div>
      <div class="col-md-3">
        <label class="form-label" for="year">Release year</label>
        <input id="year" type="number" class="form-control" formControlName="releaseYear"
               [class.is-invalid]="form.controls.releaseYear.invalid" />
      </div>
      <div class="col-md-3">
        <label class="form-label" for="rating">Rating</label>
        <select id="rating" class="form-select" formControlName="maturityRating">
          <option [ngValue]="null">—</option>
          @for (r of ratings; track r) {
            <option [ngValue]="r">{{ r }}</option>
          }
        </select>
      </div>
      <div class="col-md-6">
        <label class="form-label" for="category">Category</label>
        <select id="category" class="form-select" formControlName="categoryId">
          <option [ngValue]="null">—</option>
          @for (c of categories(); track c.id) {
            <option [ngValue]="c.id">{{ c.name }}</option>
          }
        </select>
      </div>
      <div class="col-12">
        <label class="form-label" for="poster">Poster URL</label>
        <input id="poster" class="form-control" formControlName="posterUrl" placeholder="https://…"
               [class.is-invalid]="form.controls.posterUrl.invalid" />
        <div class="invalid-feedback">Must be an http(s) URL.</div>
      </div>
      <div class="col-12">
        <button class="btn btn-primary" type="submit" [disabled]="busy()">{{ current() ? 'Save changes' : 'Create draft' }}</button>
      </div>
    </form>

    @if (current(); as t) {
      <h2 class="h5">{{ t.type === 'SERIES' ? 'Episodes' : 'Video' }}</h2>
      <ul class="list-group mb-3">
        @for (e of t.episodes; track e.id) {
          <li class="list-group-item d-flex gap-3">
            <span class="text-secondary">S{{ e.seasonNumber }}E{{ e.episodeNumber }}</span>
            <span class="me-auto">{{ e.name }}</span>
            <span class="text-secondary small">{{ e.durationSeconds | duration }}</span>
            <button class="btn btn-sm btn-link text-danger p-0" (click)="removeEpisode(e.id)">Remove</button>
          </li>
        } @empty {
          <li class="list-group-item text-secondary">Nothing yet. Add the HLS playlist below.</li>
        }
      </ul>
      <form [formGroup]="episodeForm" (ngSubmit)="addEpisode()" class="row g-2 align-items-end" novalidate>
        <div class="col-6 col-md-1"><label class="form-label small">Season</label><input type="number" class="form-control" formControlName="seasonNumber" /></div>
        <div class="col-6 col-md-1"><label class="form-label small">Ep.</label><input type="number" class="form-control" formControlName="episodeNumber" /></div>
        <div class="col-md-3"><label class="form-label small">Name</label><input class="form-control" formControlName="name" /></div>
        <div class="col-md-2"><label class="form-label small">Minutes</label><input type="number" class="form-control" formControlName="minutes" /></div>
        <div class="col-md-3"><label class="form-label small">HLS path</label><input class="form-control" formControlName="streamPath" placeholder="show/s1e1/master.m3u8" /></div>
        <div class="col-md-2"><button class="btn btn-outline-primary w-100" type="submit" [disabled]="busy()">Add</button></div>
      </form>
    }
  `,
})
export class TitleEditorPage implements OnInit {
  private readonly admin = inject(AdminService);
  private readonly catalog = inject(CatalogService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);

  /** Route param: a numeric id, or absent for "new". */
  readonly id = input<string>();

  readonly ratings = MATURITY_RATINGS;
  readonly current = signal<TitleDetail | null>(null);
  readonly busy = signal(false);
  readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);
  readonly categories = toSignal(this.catalog.categories().pipe(catchError(() => of([]))), { initialValue: [] });

  readonly form = this.fb.group({
    name: this.fb.nonNullable.control('', [Validators.required, Validators.maxLength(160)]),
    type: this.fb.nonNullable.control<TitleType>('MOVIE'),
    description: this.fb.control<string | null>(null),
    releaseYear: this.fb.control<number | null>(null, [Validators.min(1900), Validators.max(2100)]),
    maturityRating: this.fb.control<string | null>(null),
    posterUrl: this.fb.control<string | null>(null, [Validators.pattern(/^https?:\/\/.+/)]),
    categoryId: this.fb.control<number | null>(null),
  });

  readonly episodeForm = this.fb.nonNullable.group({
    seasonNumber: [1, [Validators.required, Validators.min(1)]],
    episodeNumber: [1, [Validators.required, Validators.min(1)]],
    name: ['', Validators.required],
    minutes: [45, [Validators.required, Validators.min(1)]],
    streamPath: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9_./-]+\.m3u8$/)]],
  });

  ngOnInit(): void {
    const id = Number(this.id());
    if (id) {
      this.admin.title(id).subscribe({ next: (t) => this.load(t), error: (err) => this.fail(err) });
    }
  }

  save(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;
    const v = this.form.getRawValue();
    const req: TitleRequest = {
      ...v,
      description: v.description?.trim() || null,
      posterUrl: v.posterUrl?.trim() || null,
      version: this.current()?.version,
    };
    const existing = this.current();
    this.run(existing ? this.admin.update(existing.id, req) : this.admin.create(req), (t) => {
      this.ok(existing ? 'Saved.' : 'Draft created. Add a video, then publish.');
      if (!existing) this.router.navigate(['/admin/titles', t.id], { replaceUrl: true });
    });
  }

  publish(): void {
    this.run(this.admin.publish(this.current()!.id), () => this.ok('Published — it is now live in the catalog.'));
  }

  unpublish(): void {
    this.run(this.admin.unpublish(this.current()!.id), () => this.ok('Unpublished.'));
  }

  addEpisode(): void {
    this.episodeForm.markAllAsTouched();
    if (this.episodeForm.invalid) {
      this.message.set({ kind: 'error', text: 'Check the episode fields: the HLS path must end in .m3u8.' });
      return;
    }
    const { minutes, ...rest } = this.episodeForm.getRawValue();
    this.run(this.admin.addEpisode(this.current()!.id, { ...rest, durationSeconds: minutes * 60 }), () => {
      this.episodeForm.patchValue({ episodeNumber: this.episodeForm.controls.episodeNumber.value + 1, name: '', streamPath: '' });
      this.ok('Episode added.');
    });
  }

  removeEpisode(episodeId: number): void {
    const id = this.current()!.id;
    this.busy.set(true);
    this.admin.removeEpisode(episodeId).subscribe({
      next: () => this.admin.title(id).subscribe((t) => { this.load(t); this.busy.set(false); }),
      error: (err) => this.fail(err),
    });
  }

  private run(call: ReturnType<AdminService['publish']>, then: (t: TitleDetail) => void): void {
    this.busy.set(true);
    this.message.set(null);
    call.subscribe({
      next: (t) => {
        this.load(t);
        this.busy.set(false);
        then(t);
      },
      error: (err) => this.fail(err),
    });
  }

  private load(t: TitleDetail): void {
    this.current.set(t);
    this.form.reset({
      name: t.name,
      type: t.type,
      description: t.description,
      releaseYear: t.releaseYear,
      maturityRating: t.maturityRating,
      posterUrl: t.posterUrl,
      categoryId: t.category?.id ?? null,
    });
  }

  private ok(text: string): void {
    this.message.set({ kind: 'ok', text });
  }

  private fail(err: unknown): void {
    this.busy.set(false);
    this.message.set({ kind: 'error', text: describeError(err) });
  }
}
