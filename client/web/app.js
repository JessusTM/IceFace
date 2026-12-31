// Browser-side validation, previews, and requests for the IceFace UI.
const MAX_IMAGE_BYTES = 10 * 1024 * 1024
const controls = document.getElementById('controls')
const imageFile = document.getElementById('image-file')
const choose = document.getElementById('choose')
const mode = document.getElementById('mode')
const processButton = document.getElementById('process')
const original = document.getElementById('original')
const result = document.getElementById('result')
const statusOutput = document.getElementById('status')

/** Check the MIME types offered by the file picker. */
function isValidImageFormat(file) {
  return file != null && ['image/png', 'image/jpeg'].includes(file.type)
}

/** Check the inclusive upload limit before sending the file. */
function isValidImageSize(file) {
  return file != null && file.size > 0 && file.size <= MAX_IMAGE_BYTES
}

/** Replace the preview and release any object URL no longer displayed. */
function showOriginalImage(file) {
  if (original.firstChild) URL.revokeObjectURL(original.firstChild.src)
  original.replaceChildren()
  if (file) {
    original.append(Object.assign(new Image(), {src: URL.createObjectURL(file), alt: file.name}))
  }
}

/** Post the raw file to the local bridge and return its JSON result. */
async function sendImageToClient(file, operation) {
  const response = await fetch('/' + operation, {method: 'POST', body: file})
  const data = await response.json()
  if (!response.ok) throw new Error(data.error)
  return data
}

/** Display timings, JPEG previews, and per-image download links. */
function showResults({faceCount, timeMs, images}, filenameMode) {
  statusOutput.textContent = `Rostros detectados: ${faceCount} · Procesamiento: ${timeMs} ms`
  result.replaceChildren()
  if (images.length === 0) {
    result.textContent = 'No se encontraron rostros para extraer.'
    return
  }
  images.forEach((base64, index) => {
    const number = index + 1
    const url = 'data:image/jpeg;base64,' + base64
    const preview = Object.assign(new Image(), {src: url, alt: `Resultado ${number}`})
    const link = Object.assign(document.createElement('a'), {
      href: url,
      download: `IceFace-${filenameMode}-${number}.jpg`,
      textContent: 'Descargar JPG ↓',
    })
    const item = document.createElement('div')
    item.append(preview, ' ', link)
    result.append(item)
  })
}

/** Display a user-facing error, optionally marking a failed processing attempt. */
function showError(message, processingFailed = false) {
  statusOutput.textContent = message
  if (processingFailed) result.textContent = 'Sin resultado'
}

/** Toggle request-time controls without enabling processing for invalid files. */
function setControlsEnabled(enabled) {
  choose.disabled = mode.disabled = !enabled
  const file = imageFile.files[0]
  processButton.disabled = !enabled || !isValidImageFormat(file) || !isValidImageSize(file)
}

choose.onclick = () => imageFile.click()
controls.onchange = event => {
  statusOutput.textContent = result.textContent = ''
  if (event.target !== imageFile) return
  const file = imageFile.files[0]
  const valid = isValidImageFormat(file) && isValidImageSize(file)
  showOriginalImage(valid ? file : null)
  setControlsEnabled(true)
  if (file && !valid) showError('Elige un JPG o PNG de hasta 10 MB.')
}

processButton.onclick = async () => {
  setControlsEnabled(false)
  result.textContent = 'Procesando…'
  statusOutput.textContent = 'Enviando al servidor Ice…'
  try {
    const data = await sendImageToClient(imageFile.files[0], mode.value)
    showResults(data, mode.selectedOptions[0].dataset.filename)
  } catch (error) {
    const message = error instanceof TypeError ? 'Revisa que el cliente Python esté activo.' : error.message
    showError(message, true)
  } finally {
    setControlsEnabled(true)
  }
}
