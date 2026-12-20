import Ajv from 'ajv';
import fs from 'node:fs';
import path from 'node:path';

const ajv = new Ajv({ allErrors: true, strict: false });

export function loadJsonFile<T = unknown>(relativePath: string): T {
  const fullPath = path.resolve(__dirname, '..', '..', 'tests', relativePath);
  return JSON.parse(fs.readFileSync(fullPath, 'utf-8')) as T;
}

export function validateAgainstSchema(payload: unknown, schemaRelativePath: string): void {
  const schema = loadJsonFile<object>(schemaRelativePath);
  const validate = ajv.compile(schema);
  const valid = validate(payload);
  if (!valid) {
    throw new Error(`Schema validation failed (${schemaRelativePath}): ${ajv.errorsText(validate.errors)}`);
  }
}
