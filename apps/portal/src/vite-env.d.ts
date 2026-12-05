/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** The gateway origin (nginx locally, APIM in Azure). Read by the API client (NIS-8). */
  readonly VITE_API_BASE_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
