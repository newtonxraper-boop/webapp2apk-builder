'use strict';

/**
 * Saved pages only (desktop twin of the Android rule).
 * A page of the app's own site that has a plain address (no ?query) and is an ordinary page (no file extension, or
 * .php/.html/.htm) is opened from its saved copy; if it is not saved yet it is downloaded and saved first. Login,
 * payment-type pages, downloads and anything with a ?query are never touched and load normally.
 */
const SAVED_EXT = /\.(php|html?)$/i;

function isSavedOnlyUrl(url, appUrl, isCacheable) {
  try {
    const u = new URL(url);
    if (u.protocol !== 'https:' && u.protocol !== 'http:') return false;
    if (u.search) return false;
    const a = new URL(appUrl);
    if (u.hostname.toLowerCase() !== a.hostname.toLowerCase()) return false;
    const last = u.pathname.split('/').pop();
    if (last.includes('.') && !SAVED_EXT.test(last)) return false;
    return typeof isCacheable === 'function' ? !!isCacheable(url) : true;
  } catch (e) {
    return false;
  }
}

module.exports = { isSavedOnlyUrl };
