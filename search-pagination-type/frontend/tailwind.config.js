/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: { ink: '#0b1220', panel: '#111b2f', cyan: '#22d3ee' },
      boxShadow: { glow: '0 0 30px rgba(34, 211, 238, 0.08)' },
    },
  },
  plugins: [],
}
