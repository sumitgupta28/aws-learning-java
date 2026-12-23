/** @type {import('tailwindcss').Config} */
export default {
  content: ["./index.html", "./src/**/*.{ts,tsx}"],
  theme: {
    extend: {
      colors: {
        ink: "#17211b",
        paper: "#f6f4ec",
        moss: "#1f6f50",
        lime: "#b6e36f",
        ember: "#dc6b35",
      },
      boxShadow: {
        panel: "0 18px 45px rgba(23, 33, 27, 0.08)",
      },
    },
  },
  plugins: [],
};
