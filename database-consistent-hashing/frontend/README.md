# Consistent hashing dashboard

Vite, React, TypeScript, Tailwind CSS, Axios and Lucide React console for the sharded profile backend.

```bash
npm install
npm run dev
npm run build
```

The dev server listens on port 5173 and calls `http://localhost:8080` by default. Set `VITE_API_URL` to override the
backend URL. The dashboard polls cluster topology every second and includes migration controls, a profile tester,
request simulator, and routing audit terminal.
