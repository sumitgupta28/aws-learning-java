/** @type {import('tailwindcss').Config} */
export default {
  content: ["./index.html", "./src/**/*.{js,ts,jsx,tsx}"],
  theme: {
    extend: {
      colors: {
        ink: "#17211d",
        cream: "#f5f3eb",
        mint: "#bce9cc",
        emerald: "#167654",
        coral: "#f27556",
      },
      boxShadow: {
        panel: "0 18px 50px rgba(23, 33, 29, 0.08)",
      },
    },
  },
  plugins: [],
};
