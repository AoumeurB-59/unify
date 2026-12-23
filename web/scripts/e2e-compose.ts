import { spawnSync, type SpawnSyncReturns } from 'node:child_process';
import path from 'node:path';

const WEB_DIR = path.resolve(import.meta.dirname, '..');
const REPO_ROOT = path.resolve(WEB_DIR, '..');
const ENV_FILE = 'e2e.env';
const CORE_SERVICES = ['postgres', 'keycloak', 'mailpit', 'backend', 'worker', 'web'];

function run(
  command: string,
  args: string[],
  options: { cwd: string; allowFailure?: boolean },
): SpawnSyncReturns<Buffer> {
  const result = spawnSync(command, args, { cwd: options.cwd, stdio: 'inherit' });
  if (result.error !== undefined) {
    throw result.error;
  }
  if (result.status !== 0 && options.allowFailure !== true) {
    throw new Error(`${command} ${args.join(' ')} a échoué (code ${String(result.status)})`);
  }
  return result;
}

function compose(args: string[], allowFailure = false): void {
  run('docker', ['compose', '--env-file', ENV_FILE, ...args], {
    cwd: REPO_ROOT,
    allowFailure,
  });
}

function main(): number {
  // Pile fraîche : volumes supprimés puis services cœur démarrés et attendus en santé.
  compose(['down', '-v', '--remove-orphans'], true);
  compose(['up', '-d', '--build', '--wait', '--wait-timeout', '2400', ...CORE_SERVICES]);

  const cli = path.join(WEB_DIR, 'node_modules', '@playwright', 'test', 'cli.js');
  const result = run(
    process.execPath,
    [cli, 'test', '--config', 'playwright.compose.config.ts', ...process.argv.slice(2)],
    { cwd: WEB_DIR, allowFailure: true },
  );
  return result.status ?? 1;
}

process.exitCode = main();
