/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        navy: {
          950: '#0A1128',
          900: '#101A3C',
          800: '#16224D',
          700: '#1D2C5F',
          600: '#26397A',
        },
        accent: {
          DEFAULT: '#2563EB',
          soft: '#EFF4FF',
        },
      },
      boxShadow: {
        card: '0 1px 2px rgba(16,26,60,.05), 0 10px 28px -14px rgba(16,26,60,.14)',
        pop: '0 16px 48px -12px rgba(10,17,40,.35)',
        glow: '0 0 0 1px rgba(37,99,235,.15), 0 8px 30px -8px rgba(37,99,235,.45)',
      },
      fontFamily: {
        sans: ['Inter', 'Segoe UI', 'system-ui', 'sans-serif'],
      },
    },
  },
  plugins: [],
};
