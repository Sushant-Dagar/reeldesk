import { Component, ElementRef, OnDestroy, effect, input, output, signal, viewChild } from '@angular/core';
import type Hls from 'hls.js';

/** Plays an HLS manifest: native on Safari/iOS, hls.js (lazy-loaded chunk) everywhere else. */
@Component({
  selector: 'app-hls-player',
  template: `
    <div class="ratio ratio-16x9 bg-black rounded overflow-hidden">
      <video #video controls playsinline class="w-100 h-100"></video>
    </div>
    @if (error()) {
      <div class="alert alert-warning mt-2 mb-0">{{ error() }}</div>
    }
  `,
})
export class HlsPlayer implements OnDestroy {
  readonly src = input.required<string>();
  readonly autoplay = input(true);
  /** Playback position in whole seconds: every ~15 s while playing, and on pause/end. */
  readonly progress = output<number>();
  protected readonly error = signal<string | null>(null);
  private lastReported = 0;

  private readonly video = viewChild.required<ElementRef<HTMLVideoElement>>('video');
  private hls: Hls | null = null;

  constructor() {
    effect(() => {
      const url = this.src();
      void this.load(url, this.video().nativeElement);
    });
  }

  private async load(url: string, el: HTMLVideoElement): Promise<void> {
    this.error.set(null);
    this.hls?.destroy();
    this.hls = null;
    this.lastReported = 0;
    const report = () => {
      this.lastReported = el.currentTime;
      this.progress.emit(Math.floor(el.currentTime));
    };
    el.ontimeupdate = () => {
      if (Math.abs(el.currentTime - this.lastReported) >= 15) report();
    };
    el.onpause = report;
    el.onended = report;

    if (el.canPlayType('application/vnd.apple.mpegurl')) {
      el.src = url;
    } else {
      const { default: HlsLib } = await import('hls.js');
      if (!HlsLib.isSupported()) {
        this.error.set('This browser cannot play HLS video.');
        return;
      }
      const hls = new HlsLib({ enableWorker: true });
      hls.on(HlsLib.Events.ERROR, (_evt, data) => {
        if (data.fatal) this.error.set(`Playback error: ${data.details}`);
      });
      hls.loadSource(url);
      hls.attachMedia(el);
      this.hls = hls;
    }
    if (this.autoplay()) {
      el.play().catch(() => {
        /* autoplay blocked; the user can press play */
      });
    }
  }

  ngOnDestroy(): void {
    this.hls?.destroy();
  }
}
