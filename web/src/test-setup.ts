import '@testing-library/jest-dom/vitest';

// jsdom has no ResizeObserver or canvas drawing; give the components harmless stand-ins.
class RO {
  constructor(private cb: ResizeObserverCallback) {}
  observe() { this.cb([], this as unknown as ResizeObserver); }
  unobserve() {}
  disconnect() {}
}
(globalThis as unknown as { ResizeObserver: unknown }).ResizeObserver = RO;
HTMLCanvasElement.prototype.getContext = (() => null) as unknown as HTMLCanvasElement['getContext'];
