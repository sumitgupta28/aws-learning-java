---
applyTo: "apps/web/**/*.{ts,tsx,js,jsx},packages/ui/**/*.{ts,tsx,js,jsx}"
---
# React + Tailwind CSS Frontend Standards

## Component Architecture
- **Functional components & TypeScript:** Write all components as typed functional components. Explicitly type component props with `interface` or `type` (avoid `React.FC` unless `children` typing is specifically needed).
- **Single responsibility:** Keep components focused on UI rendering. Extract complex business logic, form state, and data-fetching into custom hooks (`use*`).
- **Design system first:** Reuse shared primitives from `packages/ui` (buttons, inputs, modals, typography) before building custom elements.
- **Explicit UI states:** Always handle loading (skeletons/spinners), empty, and error states for asynchronous data.

## React Hooks & State Management
- **Minimal `useEffect`:** Avoid `useEffect` for derived state or event-driven logic. Compute derived values inline during render (or with `useMemo` only when profiling shows an expensive calculation).
- **Clean dependencies:** Never suppress `react-hooks/exhaustive-deps` warnings; refactor unstable callbacks or objects instead.
- **State colocation:** Keep state as close as possible to the components that use it; lift state or use global/server state tools only when shared across distant trees.

## Tailwind CSS & Styling
- **Utility-first styling:** Style components using Tailwind utility classes rather than separate `.css` files or inline `style={{}}` attributes (reserve `style` only for truly dynamic values like coordinates or CSS custom properties).
- **Class merging:** Use a class-merging helper (e.g., `cn()` combining `clsx` + `tailwind-merge`) when accepting external `className` props or toggling conditional styles.
- **No dynamic string interpolation:** Never construct Tailwind class names dynamically via string concatenation (e.g., ``bg-${color}-500``), as Tailwind's compiler cannot detect them. Map variants to complete static class strings.
- **Design tokens:** Use theme tokens (`bg-primary`, `text-muted-foreground`, spacing scale) instead of arbitrary bracket values (`bg-[#1a2b3c]`, `p-[13px]`) unless strictly necessary.
- **Responsive & dark mode:** Build mobile-first (`base` -> `sm:` -> `md:` -> `lg:`) and include `dark:` variants when supporting dark themes.

## Accessibility & Performance
- **Semantic HTML:** Use native interactive elements (`<button>`, `<a>`, `<label>`, `<dialog>`) instead of clickable `<div>` or `<span>` elements.
- **Keyboard & screen readers:** Include descriptive `aria-label` attributes on icon-only buttons and ensure visible focus rings (`focus-visible:outline-none focus-visible:ring-2`).
- **List keys & code splitting:** Use stable, unique IDs for list `key` props (never array indexes on dynamic lists) and lazy-load heavy route-level views or modals.
- **Performance optimization:** Memoize expensive calculations with `useMemo`, stable callbacks with `useCallback`, and avoid unnecessary re-renders by properly managing component state and props.
- **Lazy loading & code splitting:** Dynamically import heavy components and route-level views to reduce initial bundle size and improve load times.
- **Image optimization:** Use responsive images (`<img srcSet>` or `next/image` for Next.js) and modern formats (WebP, AVIF) to improve load times and reduce bandwidth usage.
- **Code splitting for libraries:** Only import heavy libraries when needed (e.g., dynamic `import()` for charting libraries) to avoid bloating the initial bundle.
- **Avoid unnecessary re-renders:** Use `React.memo` for functional components and `PureComponent` for class components to prevent re-rendering when props have not changed.
- **Virtualization for large lists:** Use libraries like `react-window` or `react-virtualized` to efficiently render large lists by only rendering visible items.
- **Debouncing & throttling:** Apply debouncing or throttling techniques for expensive operations triggered by frequent events (e.g., scroll, resize, input) to improve performance.  
- **Web Vitals & monitoring:** Regularly measure and monitor Core Web Vitals (LCP, FID, CLS) and other performance metrics to identify and address bottlenecks in real-world usage.
- **Server-side rendering & caching:** Leverage server-side rendering (SSR) and caching strategies to improve initial load performance and reduce client-side computation.
- **Prefetching & preloading:** Use resource hints like `<link rel="prefetch">` and `<link rel="preload">` to load critical assets and data ahead of time, improving perceived performance.
- **Caching strategies:** Implement effective caching strategies (e.g., HTTP caching, service workers) to reduce redundant network requests and improve load times.
- **Content Delivery Network (CDN):** Utilize CDNs to serve static assets from geographically distributed servers, reducing latency and improving load times for users worldwide.
- **Critical CSS & JS:** Inline critical CSS and defer non-critical CSS and JavaScript to improve initial render performance and reduce render-blocking resources.  
