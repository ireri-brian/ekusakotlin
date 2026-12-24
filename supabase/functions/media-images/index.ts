import { createClient } from 'npm:@supabase/supabase-js@2'
import { S3Client, PutObjectCommand, GetObjectCommand, DeleteObjectCommand } from 'npm:@aws-sdk/client-s3@3.750.0'

const limit = 4 * 1024 * 1024
const env = (name: string) => {
  const value = Deno.env.get(name)
  if (!value) throw new Error(`Missing ${name}`)
  return value
}
const r2 = new S3Client({
  region: 'auto',
  endpoint: `https://${env('R2_ACCOUNT_ID')}.r2.cloudflarestorage.com`,
  credentials: { accessKeyId: env('R2_ACCESS_KEY_ID'), secretAccessKey: env('R2_SECRET_ACCESS_KEY') },
  requestChecksumCalculation: 'WHEN_REQUIRED',
  responseChecksumValidation: 'WHEN_REQUIRED',
})
const bucket = env('R2_BUCKET_NAME')
const admin = createClient(env('SUPABASE_URL'), env('SUPABASE_SERVICE_ROLE_KEY'))
const reply = (status: number, message: string) => Response.json({ error: message }, { status })

function imageType(bytes: Uint8Array): string | null {
  if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) return 'image/jpeg'
  if (bytes.length >= 8 && [137, 80, 78, 71, 13, 10, 26, 10].every((v, i) => bytes[i] === v)) return 'image/png'
  if (bytes.length >= 12 && new TextDecoder().decode(bytes.subarray(0, 4)) === 'RIFF' && new TextDecoder().decode(bytes.subarray(8, 12)) === 'WEBP') return 'image/webp'
  return null
}

Deno.serve(async (request) => {
  const token = request.headers.get('Authorization')?.match(/^Bearer (.+)$/i)?.[1]
  if (!token) return reply(401, 'Sign in to share images.')
  const client = createClient(env('SUPABASE_URL'), env('SUPABASE_ANON_KEY'), {
    global: { headers: { Authorization: `Bearer ${token}` } },
    auth: { persistSession: false, autoRefreshToken: false },
  })
  try {
    const { data: { user }, error: authError } = await client.auth.getUser(token)
    if (authError || !user) return reply(401, 'Please sign in again.')
    if (request.method === 'GET') {
      const params = new URL(request.url).searchParams
      const once = params.get('once')
      let key = params.get('key')
      if (once) {
        const { data, error } = await client.rpc('claim_once_photo', { target_message: once })
        if (error || !data) return reply(404, 'This photo is unavailable or has already been opened.')
        key = data
      }
      if (!key) return reply(400, 'Image key is required.')
      if (!once) {
        const { data: allowed, error } = await client.rpc('can_read_chat_image', { image_key: key })
        if (error || !allowed) return reply(404, 'Image unavailable.')
      }
      const object = await r2.send(new GetObjectCommand({ Bucket: bucket, Key: key }))
      const bytes = await object.Body!.transformToByteArray()
      return new Response(bytes, {
        headers: {
          'Content-Type': object.ContentType || 'application/octet-stream',
          'Content-Length': String(bytes.byteLength),
          'Cache-Control': once ? 'no-store' : 'private, max-age=60',
        },
      })
    }
    if (request.method !== 'POST') return reply(405, 'Method not allowed.')
    if (Number(request.headers.get('Content-Length') || 0) > limit) return reply(413, 'Images must be 4 MB or smaller.')
    const reader = request.body?.getReader()
    if (!reader) return reply(400, 'Choose an image.')
    const chunks: Uint8Array[] = []
    let length = 0
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      length += value.length
      if (length > limit) { await reader.cancel(); return reply(413, 'Images must be 4 MB or smaller.') }
      chunks.push(value)
    }
    const bytes = new Uint8Array(length)
    let offset = 0
    for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.length }
    const type = imageType(bytes)
    if (!type) return reply(415, 'Choose a JPEG, PNG, or WebP image.')
    const key = `images/${user.id}/${crypto.randomUUID()}`
    await r2.send(new PutObjectCommand({ Bucket: bucket, Key: key, Body: bytes, ContentType: type }))
    const { error } = await admin.from('image_assets').insert({ object_key: key, owner_id: user.id, content_type: type, byte_length: length })
    if (error) {
      await r2.send(new DeleteObjectCommand({ Bucket: bucket, Key: key }))
      throw error
    }
    return Response.json({ key })
  } catch (error) {
    console.error('Image request failed', error)
    return reply(500, 'Could not load or upload the image. Please try again.')
  }
})
