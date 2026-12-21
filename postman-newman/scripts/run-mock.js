const { spawn } = require('node:child_process');
const path = require('node:path');
const { startMockServer } = require('./mock-server');

function runNewman(args) {
  return new Promise((resolve) => {
    const child = spawn('newman', args, {
      stdio: 'inherit',
      shell: process.platform === 'win32',
    });
    child.on('close', (code) => resolve(code ?? 1));
  });
}

async function main() {
  const useData = process.argv.includes('--data');
  const rootDir = path.resolve(__dirname, '..');
  const { server, baseUrl } = await startMockServer();
  console.log(`Started local mock server at ${baseUrl}`);

  const args = [
    'run',
    path.join(rootDir, 'collections', 'restful-booker.postman_collection.json'),
    '-e',
    path.join(rootDir, 'environments', 'mock.postman_environment.json'),
    '--env-var',
    `baseUrl=${baseUrl}`,
    '--reporters',
    'cli,junit,htmlextra',
    '--reporter-junit-export',
    path.join(rootDir, 'reports', 'newman-report.xml'),
    '--reporter-htmlextra-export',
    path.join(rootDir, 'reports', 'newman-report.html'),
  ];

  if (useData) {
    args.push('-d', path.join(rootDir, 'data', 'bookings-data.json'));
  }

  try {
    process.exitCode = await runNewman(args);
  } finally {
    if (typeof server.closeAllConnections === 'function') {
      server.closeAllConnections();
    }
    await new Promise((resolve) => server.close(resolve));
  }
}

main();
