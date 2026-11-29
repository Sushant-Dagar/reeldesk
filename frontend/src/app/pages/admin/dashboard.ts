import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, of } from 'rxjs';
import { AdminService } from '../../core/admin.service';
import { DashboardStats } from '../../core/models';

@Component({
  selector: 'app-dashboard',
  imports: [RouterLink],
  template: `
    <div class="d-flex align-items-center mb-4">
      <h1 class="h3 me-auto mb-0">Dashboard</h1>
      <a class="btn btn-primary" routerLink="/admin/titles/new">New title</a>
    </div>
    @if (stats(); as s) {
      <div class="row g-3">
        @for (tile of tiles(s); track tile.label) {
          <div class="col-6 col-md-4 col-lg-2">
            <div class="card text-center h-100">
              <div class="card-body">
                <div class="display-6">{{ tile.value }}</div>
                <div class="text-secondary small">{{ tile.label }}</div>
              </div>
            </div>
          </div>
        }
      </div>
    } @else {
      <div class="text-secondary">Loading…</div>
    }
  `,
})
export class DashboardPage {
  private readonly admin = inject(AdminService);
  readonly stats = toSignal(this.admin.dashboard().pipe(catchError(() => of(null))));

  tiles(s: DashboardStats) {
    return [
      { label: 'Titles', value: s.totalTitles },
      { label: 'Published', value: s.published },
      { label: 'Drafts', value: s.drafts },
      { label: 'Archived', value: s.archived },
      { label: 'Episodes', value: s.episodes },
      { label: 'Users', value: s.users },
    ];
  }
}
