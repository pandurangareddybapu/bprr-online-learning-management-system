import nextVitals from "eslint-config-next/core-web-vitals";
import nextTs from "eslint-config-next/typescript";

const config = [
  ...nextVitals,
  ...nextTs,
  { ignores: [".next/**", "node_modules/**", "next-env.d.ts", "playwright-report/**"] },
  { rules: { "@typescript-eslint/no-explicit-any": "off", "@next/next/no-img-element": "off" } }, // images come from short-lived signed URLs
];
export default config;
