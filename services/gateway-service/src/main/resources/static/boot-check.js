// Boot watchdog: Angular replaces the contents of <nova-root> (including the
// #boot-fallback loading message) when it renders. If the fallback is still
// there after ~8s, bootstrap failed (e.g. blocked bundle, CSP, stale build),
// so replace the spinner text with a clear, actionable error instead of
// leaving a silent white screen.
(function () {
  setTimeout(function () {
    var fallback = document.getElementById('boot-fallback');
    if (!fallback) return; // Angular rendered: nothing to do.
    fallback.className = 'boot-fallback boot-error';
    fallback.textContent = '';
    var title = document.createElement('strong');
    title.textContent = 'NovaBank could not start';
    var body = document.createElement('p');
    body.textContent =
      'The application did not load. Open the browser console (F12) to see the error, ' +
      'then rebuild and restart: run ./build.sh followed by ./start.sh, and hard-refresh ' +
      'this page (Ctrl/Cmd+Shift+R) to clear any stale cached bundle.';
    fallback.appendChild(title);
    fallback.appendChild(body);
  }, 8000);
})();
