export function isShowcaseEnabled(): boolean {
  return (
    import.meta.env.DEV ||
    import.meta.env.MODE === 'demo' ||
    import.meta.env.VITE_DESIGN_SYSTEM_SHOWCASE === 'true'
  );
}
