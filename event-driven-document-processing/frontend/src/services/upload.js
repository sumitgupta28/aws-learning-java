export function uploadToPresignedUrl(url, file, onProgress) {
  return new Promise((resolve, reject) => {
    const request = new XMLHttpRequest()
    request.open('PUT', url)
    request.setRequestHeader('Content-Type', file.type)
    request.upload.addEventListener('progress', (event) => {
      if (event.lengthComputable) {
        onProgress(Math.round((event.loaded / event.total) * 100))
      }
    })
    request.addEventListener('load', () => {
      if (request.status >= 200 && request.status < 300) {
        resolve()
      } else {
        reject(new Error(`S3 upload failed with HTTP ${request.status}`))
      }
    })
    request.addEventListener('error', () => reject(new Error('S3 upload failed. Check the network and CORS policy.')))
    request.addEventListener('abort', () => reject(new Error('Upload was cancelled.')))
    request.send(file)
  })
}
