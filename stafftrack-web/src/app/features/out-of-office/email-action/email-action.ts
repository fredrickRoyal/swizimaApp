import { CommonModule, isPlatformBrowser } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  OnInit,
  PLATFORM_ID,
  computed,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import {
  OutOfOfficeApiDto,
  StaffTrackApiService,
  extractApiErrorMessage,
  sanitizeOutOfOfficeId,
} from '../../../core/services/stafftrack-api.service';

type DecisionParam = 'accept' | 'reject' | null;

@Component({
  selector: 'app-out-of-office-email-action',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="email-action-shell">
      <header class="brand-header">
        <div class="brand-badge">Department of Refugees</div>
        <h1 class="brand-title">Staff Out-of-Office Notification</h1>
      </header>

      <main class="email-action-main">
        <section class="action-card">
          @if (loading()) {
            <div class="progress-wrap">
              <progress class="action-progress" aria-label="Processing Out-of-Office decision"></progress>
              <p class="progress-caption">
                {{
                  activeDecision() === 'accept'
                    ? 'Accepting Out-of-Office Notification…'
                    : activeDecision() === 'reject'
                      ? 'Rejecting Out-of-Office Notification…'
                      : 'Loading Out-of-Office Notification…'
                }}
              </p>
            </div>
          }

          @if (errorMessage()) {
            <div class="banner banner-error" role="alert">
              <svg aria-hidden="true" viewBox="0 0 24 24" class="banner-icon">
                <path
                  fill="currentColor"
                  d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-2h2v2zm0-4h-2V7h2v6z"
                />
              </svg>
              <div>
                <strong>Unable to update notification</strong>
                <p>{{ errorMessage() }}</p>
              </div>
            </div>
          }

          @if (!loading() && statusBanner(); as banner) {
            <div
              class="banner"
              [class.banner-accepted]="banner.tone === 'accepted'"
              [class.banner-rejected]="banner.tone === 'rejected'"
              [class.banner-pending]="banner.tone === 'pending'"
              role="status"
            >
              @if (banner.tone === 'accepted') {
                <svg aria-hidden="true" viewBox="0 0 24 24" class="banner-icon">
                  <path
                    fill="currentColor"
                    d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15l-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z"
                  />
                </svg>
              } @else if (banner.tone === 'rejected') {
                <svg aria-hidden="true" viewBox="0 0 24 24" class="banner-icon">
                  <path
                    fill="currentColor"
                    d="M12 2C6.47 2 2 6.47 2 12s4.47 10 10 10 10-4.47 10-10S17.53 2 12 2zm5 13.59L15.59 17 12 13.41 8.41 17 7 15.59 10.59 12 7 8.41 8.41 7 12 10.59 15.59 7 17 8.41 13.41 12 17 15.59z"
                  />
                </svg>
              }
              <div>
                <strong>{{ banner.heading }}</strong>
                <p>{{ banner.detail }}</p>
              </div>
            </div>
          }

          @if (notification(); as item) {
            <table class="details-table">
              <caption class="visually-hidden">
                Out-of-Office Notification {{ item.referenceNumber }} summary
              </caption>
              <tbody>
                <tr>
                  <th scope="row">Reference No.</th>
                  <td>{{ item.referenceNumber }}</td>
                </tr>
                <tr>
                  <th scope="row">Staff Name</th>
                  <td>
                    <strong>{{ item.officerName }}</strong>
                    @if (formatDesignation(item); as designation) {
                      <span> ({{ designation }})</span>
                    }
                  </td>
                </tr>
                <tr>
                  <th scope="row">Department &amp; Station</th>
                  <td>{{ item.department }} · {{ item.dutyStation }}</td>
                </tr>
                <tr>
                  <th scope="row">Destination &amp; Host</th>
                  <td>
                    <strong>{{ item.destination }}</strong> — {{ item.hostOrganization }}
                  </td>
                </tr>
                <tr>
                  <th scope="row">Scheduled Dates</th>
                  <td>
                    @if (item.timeNotApplicable || (!item.startTime && !item.endTime)) {
                      {{ item.startDate }} → {{ item.endDate }} (Time not applicable)
                    } @else {
                      {{ item.startDate }}{{ item.startTime ? ' (' + item.startTime.slice(0, 5) + ')' : '' }} → {{ item.endDate }}{{ item.endTime ? ' (' + item.endTime.slice(0, 5) + ')' : '' }}
                    }
                  </td>
                </tr>
                <tr>
                  <th scope="row">Purpose</th>
                  <td>{{ item.purpose }}</td>
                </tr>
                <tr>
                  <th scope="row">Status</th>
                  <td>
                    <span
                      class="status-pill"
                      [class.pill-accepted]="item.unitHeadApprovalStatus === 'ACCEPTED'"
                      [class.pill-rejected]="item.unitHeadApprovalStatus === 'REJECTED'"
                    >
                      {{ formatApprovalStatus(item) }}
                    </span>
                  </td>
                </tr>
                @if (item.unitHeadComment) {
                  <tr>
                    <th scope="row">Supervisor Comment</th>
                    <td>{{ item.unitHeadComment }}</td>
                  </tr>
                }
              </tbody>
            </table>

            @if (!isDecisionFinalized()) {
              <form class="decision-form" (ngSubmit)="$event.preventDefault()">
                <div class="field-group">
                  <label for="reviewer-note">
                    {{
                      activeDecision() === 'reject'
                        ? 'Reason / Comment for Rejection *'
                        : 'Supervisor / Unit Head Comment (optional)'
                    }}
                  </label>
                  <textarea
                    id="reviewer-note"
                    name="comment"
                    rows="3"
                    [(ngModel)]="commentText"
                    [required]="activeDecision() === 'reject'"
                    [attr.aria-invalid]="commentError() ? 'true' : null"
                    [placeholder]="
                      activeDecision() === 'reject'
                        ? 'Enter the reason or comment for rejecting this Out-of-Office Notification…'
                        : 'Add an optional note or reason…'
                    "
                  ></textarea>
                  @if (commentError()) {
                    <p class="field-error" role="alert">{{ commentError() }}</p>
                  }
                </div>

                <div class="button-row">
                  <button
                    type="button"
                    class="btn btn-accept"
                    [disabled]="submitting()"
                    (click)="executeDecision('accept')"
                  >
                    &#10003; Accept Notification
                  </button>
                  <button
                    type="button"
                    class="btn btn-reject"
                    [disabled]="submitting()"
                    (click)="executeDecision('reject')"
                  >
                    &#10005; {{ activeDecision() === 'reject' ? 'Confirm Reject' : 'Reject Notification' }}
                  </button>
                  <a
                    class="btn btn-outline"
                    [routerLink]="['/out-of-office', item.id, 'view-report']"
                  >
                    View Notification
                  </a>
                </div>
              </form>
            } @else {
              <div class="decision-form">
                <div class="button-row">
                  <a
                    class="btn btn-outline"
                    [routerLink]="['/out-of-office', item.id, 'view-report']"
                  >
                    View Notification
                  </a>
                </div>
              </div>
            }
          }
        </section>
      </main>
    </div>
  `,
  styles: [
    `
      :host {
        display: block;
        min-height: 100dvh;
        background: #f4f6f8;
        color: #0f172a;
        font-family: Inter, system-ui, -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif;
      }

      .email-action-shell {
        max-width: 40rem;
        margin: 0 auto;
        padding: 2rem 1rem 3rem;
      }

      .brand-header {
        background: #005eb8;
        color: #ffffff;
        padding: 1.25rem 1.5rem;
        border-radius: 0.75rem 0.75rem 0 0;
      }

      .brand-badge {
        font-size: 0.75rem;
        font-weight: 700;
        text-transform: uppercase;
        letter-spacing: 0.06em;
        opacity: 0.92;
      }

      .brand-title {
        margin: 0.25rem 0 0;
        font-size: 1.25rem;
        font-weight: 700;
        line-height: 1.3;
      }

      .action-card {
        background: #ffffff;
        border: 1px solid #cbd5e1;
        border-top: 0;
        border-radius: 0 0 0.75rem 0.75rem;
        padding: 1.5rem;
        box-shadow: 0 6px 20px rgba(15, 23, 42, 0.06);
      }

      .progress-wrap {
        padding: 1rem 0;
        text-align: center;
      }

      .action-progress {
        width: 100%;
        height: 0.5rem;
      }

      .progress-caption {
        margin: 0.75rem 0 0;
        font-size: 0.9375rem;
        color: #334155;
      }

      .banner {
        display: flex;
        align-items: flex-start;
        gap: 0.75rem;
        padding: 1rem 1.125rem;
        border-radius: 0.625rem;
        margin-block-end: 1.25rem;
        line-height: 1.45;
      }

      .banner strong {
        display: block;
        font-size: 1rem;
      }

      .banner p {
        margin: 0.25rem 0 0;
        font-size: 0.875rem;
      }

      .banner-icon {
        width: 1.5rem;
        height: 1.5rem;
        flex-shrink: 0;
        margin-block-start: 0.125rem;
      }

      .banner-accepted {
        background: #f0fdf4;
        border: 1px solid #86efac;
        color: #14532d;
      }

      .banner-rejected {
        background: #fef2f2;
        border: 1px solid #fca5a5;
        color: #7f1d1d;
      }

      .banner-pending {
        background: #eff6ff;
        border: 1px solid #93c5fd;
        color: #1e3a8a;
      }

      .banner-error {
        background: #fef2f2;
        border: 1px solid #f87171;
        color: #991b1b;
      }

      .details-table {
        width: 100%;
        border-collapse: collapse;
        font-size: 0.875rem;
        margin-block-end: 1.25rem;
      }

      .details-table th,
      .details-table td {
        border: 1px solid #e2e8f0;
        padding: 0.625rem 0.75rem;
        text-align: start;
        vertical-align: top;
      }

      .details-table th {
        width: 36%;
        background: #f8fafc;
        font-weight: 600;
        color: #1e293b;
      }

      .status-pill {
        display: inline-block;
        padding: 0.2rem 0.625rem;
        border-radius: 999px;
        font-size: 0.75rem;
        font-weight: 700;
        background: #e2e8f0;
        color: #1e293b;
      }

      .pill-accepted {
        background: #dcfce7;
        color: #166534;
      }

      .pill-rejected {
        background: #fee2e2;
        color: #991b1b;
      }

      .decision-form {
        border-top: 1px solid #e2e8f0;
        padding-block-start: 1.25rem;
      }

      .field-group {
        display: flex;
        flex-direction: column;
        gap: 0.35rem;
        margin-block-end: 1rem;
      }

      .field-group label {
        font-size: 0.875rem;
        font-weight: 600;
        color: #1e293b;
      }

      .field-group textarea {
        font: inherit;
        font-size: max(1rem, 1em);
        line-height: 1.45;
        padding: 0.625rem 0.75rem;
        border: 1px solid #64748b;
        border-radius: 0.5rem;
        background: #ffffff;
        color: #0f172a;
        resize: vertical;
        box-sizing: border-box;
      }

      .field-error {
        margin: 0.25rem 0 0;
        font-size: 0.8125rem;
        font-weight: 600;
        color: #b91c1c;
      }

      .button-row {
        display: flex;
        flex-wrap: wrap;
        gap: 0.625rem;
        align-items: center;
      }

      .btn {
        display: inline-flex;
        align-items: center;
        justify-content: center;
        min-height: 48px;
        padding: 0.625rem 1.25rem;
        border-radius: 0.5rem;
        font: inherit;
        font-size: 0.875rem;
        font-weight: 700;
        text-decoration: none;
        cursor: pointer;
        border: 1px solid transparent;
        box-sizing: border-box;
      }

      .btn:disabled {
        opacity: 0.65;
        cursor: not-allowed;
      }

      .btn-accept {
        background: #15803d;
        color: #ffffff;
      }

      .btn-accept:hover:not(:disabled) {
        background: #166534;
      }

      .btn-reject {
        background: #dc2626;
        color: #ffffff;
      }

      .btn-reject:hover:not(:disabled) {
        background: #b91c1c;
      }

      .btn-secondary {
        background: #005eb8;
        color: #ffffff;
      }

      .btn-outline {
        background: #f8fafc;
        border-color: #94a3b8;
        color: #0f172a;
      }

      :where(.btn, textarea):focus-visible {
        outline: 3px solid #005eb8;
        outline-offset: 2px;
      }

      .visually-hidden:where(:not(:focus-within, :active)) {
        position: absolute !important;
        clip-path: inset(50%) !important;
        overflow: hidden !important;
        width: 1px !important;
        height: 1px !important;
        margin: -1px !important;
        padding: 0 !important;
        border: 0 !important;
        white-space: nowrap !important;
      }
    `,
  ],
})
export class OutOfOfficeEmailAction implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(StaffTrackApiService);
  private readonly titleService = inject(Title);
  private readonly platformId = inject(PLATFORM_ID);

  readonly loading = signal<boolean>(true);
  readonly submitting = signal<boolean>(false);
  readonly errorMessage = signal<string>('');
  readonly commentError = signal<string>('');
  readonly activeDecision = signal<DecisionParam>(null);
  readonly alreadyFinalized = signal<boolean>(false);
  readonly notification = signal<OutOfOfficeApiDto | null>(null);
  commentText = '';

  readonly isDecisionFinalized = computed(() => {
    const status = this.notification()?.unitHeadApprovalStatus;
    return status === 'ACCEPTED' || status === 'REJECTED';
  });

  readonly statusBanner = computed(() => {
    const item = this.notification();
    if (!item) return null;
    const wasAlreadyDone = this.alreadyFinalized();
    if (item.unitHeadApprovalStatus === 'ACCEPTED') {
      return {
        tone: 'accepted' as const,
        heading: wasAlreadyDone
          ? `Notification ${item.referenceNumber} Already Accepted`
          : `Notification ${item.referenceNumber} Accepted`,
        detail: wasAlreadyDone
          ? 'This Out-of-Office Notification was already accepted and cannot be changed.'
          : 'The Out-of-Office Notification status has been updated to Accepted and forwarded to the Overall Head for information.',
      };
    }
    if (item.unitHeadApprovalStatus === 'REJECTED') {
      return {
        tone: 'rejected' as const,
        heading: wasAlreadyDone
          ? `Notification ${item.referenceNumber} Already Rejected`
          : `Notification ${item.referenceNumber} Rejected`,
        detail: wasAlreadyDone
          ? 'This Out-of-Office Notification was already rejected and cannot be changed.'
          : 'The Out-of-Office Notification status has been updated to Rejected (Cancelled).',
      };
    }
    if (this.activeDecision() === 'reject') {
      return {
        tone: 'pending' as const,
        heading: `Reject Out-of-Office Notification (${item.referenceNumber})`,
        detail:
          'Please enter your reason or comment below, then click Confirm Reject to update the notification status.',
      };
    }
    return {
      tone: 'pending' as const,
      heading: `Review Out-of-Office Notification (${item.referenceNumber})`,
      detail: 'Select Accept or Reject below to update the notification status.',
    };
  });

  ngOnInit(): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    const id = sanitizeOutOfOfficeId(this.route.snapshot.paramMap.get('id'));
    const isRejectRoute = this.route.snapshot.routeConfig?.path?.endsWith('/reject') ?? false;
    const rawDecision = (this.route.snapshot.queryParamMap.get('decision') ?? '')
      .trim()
      .toLowerCase();
    const decision: DecisionParam =
      isRejectRoute || rawDecision === 'reject'
        ? 'reject'
        : rawDecision === 'accept'
          ? 'accept'
          : null;

    this.activeDecision.set(decision);

    if (!id) {
      this.loading.set(false);
      this.errorMessage.set('Missing Out-of-Office notification ID in link.');
      return;
    }

    void this.initAndProcess(id, decision);
  }

  private async initAndProcess(id: string, decision: DecisionParam): Promise<void> {
    this.loading.set(true);
    this.errorMessage.set('');
    try {
      const existing = await firstValueFrom(this.api.getOutOfOfficeById(id));
      if (
        existing.unitHeadApprovalStatus === 'ACCEPTED' ||
        existing.unitHeadApprovalStatus === 'REJECTED'
      ) {
        this.alreadyFinalized.set(true);
        this.notification.set(existing);
        this.commentText = existing.unitHeadComment ?? '';
        this.updatePageTitle(existing);
        this.loading.set(false);
        return;
      }

      if (decision === 'accept') {
        await this.executeDecision('accept', true);
      } else {
        this.notification.set(existing);
        this.commentText = existing.unitHeadComment ?? '';
        this.updatePageTitle(existing);
        this.loading.set(false);
      }
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
      this.loading.set(false);
    }
  }

  async executeDecision(decision: 'accept' | 'reject', initialLoad = false): Promise<void> {
    if (this.isDecisionFinalized()) return;
    const id =
      this.notification()?.id ?? sanitizeOutOfOfficeId(this.route.snapshot.paramMap.get('id'));
    if (!id) return;

    this.commentError.set('');
    if (decision === 'reject' && !this.commentText.trim()) {
      this.activeDecision.set('reject');
      this.commentError.set('Please enter a reason or comment for rejecting this notification.');
      return;
    }

    this.activeDecision.set(decision);
    if (initialLoad) {
      this.loading.set(true);
    }
    this.submitting.set(true);
    this.errorMessage.set('');

    try {
      const payload = this.commentText.trim() ? { comment: this.commentText.trim() } : {};
      const updated =
        decision === 'accept'
          ? await firstValueFrom(this.api.acceptOutOfOfficeOpen(id, payload))
          : await firstValueFrom(this.api.rejectOutOfOfficeOpen(id, payload));
      this.alreadyFinalized.set(false);
      this.notification.set(updated);
      this.commentText = updated.unitHeadComment ?? this.commentText;
      this.updatePageTitle(updated);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
      this.submitting.set(false);
    }
  }

  formatDesignation(item: OutOfOfficeApiDto): string {
    const raw = (item.officerRole ?? '').trim();
    if (!raw) return '';
    const roleCodes = new Set([
      'STAFF_OFFICER',
      'UNIT_HEAD',
      'DEPARTMENT_HEAD',
      'OVERALL_HEAD',
      'ADMIN',
      'SUPERVISOR',
      'STAFF',
    ]);
    return roleCodes.has(raw.toUpperCase()) ? '' : raw;
  }

  formatApprovalStatus(item: OutOfOfficeApiDto): string {
    if (item.unitHeadApprovalStatus === 'ACCEPTED') {
      return 'Accepted';
    }
    if (item.unitHeadApprovalStatus === 'REJECTED') {
      return 'Rejected';
    }
    return item.status || 'Pending Review';
  }

  private updatePageTitle(item: OutOfOfficeApiDto): void {
    if (item.unitHeadApprovalStatus === 'ACCEPTED') {
      this.titleService.setTitle(
        `Accepted ${item.referenceNumber} · Staff Out-of-Office Tracker`
      );
    } else if (item.unitHeadApprovalStatus === 'REJECTED') {
      this.titleService.setTitle(
        `Rejected ${item.referenceNumber} · Staff Out-of-Office Tracker`
      );
    } else {
      this.titleService.setTitle(
        `Review ${item.referenceNumber} · Staff Out-of-Office Tracker`
      );
    }
  }
}
