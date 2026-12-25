import 'zone.js';
import '@angular/compiler';
import { provideZoneChangeDetection } from '@angular/core';
import { bootstrapApplication } from '@angular/platform-browser';
import { PortalComponent } from './app/portal.component';

bootstrapApplication(PortalComponent, {
  providers: [provideZoneChangeDetection({ eventCoalescing: true })],
}).catch((err: unknown) => {
  console.error('NovaBank failed to start:', err);
  const fallback = document.getElementById('boot-fallback')
    ?? document.querySelector('nova-root');
  if (fallback) {
    fallback.className = 'boot-fallback boot-error';
    const message = err instanceof Error ? err.message : String(err);
    fallback.textContent =
      `NovaBank failed to start: ${message}. ` +
      'Check the browser console (F12) for details, then rebuild with ./build.sh, ' +
      'restart with ./start.sh and hard-refresh this page.';
  }
});
