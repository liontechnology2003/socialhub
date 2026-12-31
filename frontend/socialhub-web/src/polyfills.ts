/**
 * Polyfills for the application.
 * This file is loaded before the application bootstrap.
 */

// Polyfill for 'global' required by sockjs-client (CommonJS module)
(window as any).global = window;

// Polyfill for 'process' if needed
(window as any).process = (window as any).process || { env: {} };

// Polyfill for Buffer if needed
(window as any).Buffer = (window as any).Buffer || undefined;