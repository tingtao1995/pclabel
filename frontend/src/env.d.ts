/// <reference types="vite/client" />

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<{}, {}, any>
  export default component
}

declare module 'spark-md5' {
  const SparkMD5: {
    hash: (data: ArrayBuffer, raw?: boolean) => string
    ArrayBuffer: new () => {
      append: (chunk: ArrayBuffer) => void
      end: (raw?: boolean) => string
    }
  }
  export default SparkMD5
}
