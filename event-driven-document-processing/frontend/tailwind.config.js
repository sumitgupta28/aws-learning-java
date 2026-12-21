/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        ink: '#07111f',
        panel: '#0d1929',
        accent: '#39d5c4',
      },
      boxShadow: {
        glow: '0 24px 80px rgba(27, 209, 190, .12)',
      },
    },
  },
  plugins: [],
}
