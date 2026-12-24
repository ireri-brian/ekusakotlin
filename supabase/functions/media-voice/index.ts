import { createClient } from 'npm:@supabase/supabase-js@2'
import { S3Client, PutObjectCommand, GetObjectCommand, DeleteObjectCommand } from 'npm:@aws-sdk/client-s3@3.750.0'

const env = (name: string) => {
  const value = Deno.env.get(name)
  if (!value) throw new Error('Missing ' + name)
  return value
}
const r2 = new S3Client({ region: 'auto',
  endpoint: `https://${env('R2_ACCOUNT_ID')}.r2.cloudflarestorage.com`,
  credentials: { accessKeyId: env('R2_ACCESS_KEY_ID'), secretAccessKey: env('R2_SECRET_ACCESS_KEY') } })
const bucket = env('R2_BUCKET_NAME')
const admin = createClient(env('SUPABASE_URL'), env('SUPABASE_SERVICE_ROLE_KEY'))
const fail = (status: number) => Response.json({ error: 'Voice message unavailable.' }, { status })
const limit = 2 * 1024 * 1024

Deno.serve(async request => {
  const token = request.headers.get('Authorization')?.match(/^Bearer (.+)$/i)?.[1]
  if (!token) return fail(401)
  const client = createClient(env('SUPABASE_URL'), env('SUPABASE_ANON_KEY'), {
    global: { headers: { Authorization: `Bearer ${token}` } },
    auth: { persistSession: false, autoRefreshToken: false },
  })
  try {
    const { data: { user }, error } = await client.auth.getUser(token)
    if (error || !user) return fail(401)
    const params = new URL(request.url).searchParams
    if (request.method === 'GET') {
      const key = params.get('key')
      if (!key) return fail(400)
      const { data: allowed, error: accessError } = await client.rpc('can_read_voice', { message_key: key })
      if (accessError || !allowed) return fail(404)
      const object = await r2.send(new GetObjectCommand({ Bucket: bucket, Key: key }))
      return new Response(object.Body!.transformToWebStream(), {
        headers: { 'Content-Type': 'audio/mp4', 'Cache-Control': 'no-store' },
      })
    }
    if (request.method !== 'POST') return fail(405)
    const conversation = params.get('conversation')
    if (!conversation || !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(conversation)) return fail(400)
    const { data: allowed, error: accessError } = await client.rpc('can_send_message', { target_conversation: conversation })
    if (accessError || !allowed) return fail(403)
    const { data: active, error: activeError } = await client.rpc('current_member_is_active')
    if (activeError || !active) return fail(403)
    if (Number(request.headers.get('Content-Length') || 0) > limit || !request.body) return fail(413)
    const reader = request.body.getReader()
    const chunks: Uint8Array[] = []
    let length = 0
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      length += value.length
      if (length > limit) { await reader.cancel(); return fail(413) }
      chunks.push(value)
    }
    const bytes = new Uint8Array(length)
    let offset = 0
    for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.length }
    const decoder = new TextDecoder('latin1')
    const boxes = decoder.decode(bytes)
    if (length < 16 || decoder.decode(bytes.subarray(4, 8)) !== 'ftyp' ||
        !boxes.includes('soun') || boxes.includes('vide')) return fail(415)
    const key = `voice/${user.id}/${crypto.randomUUID()}`
    await r2.send(new PutObjectCommand({ Bucket: bucket, Key: key, Body: bytes, ContentType: 'audio/mp4' }))
    const { error: insertError } = await admin.from('voice_assets').insert({
      object_key: key, owner_id: user.id, conversation_id: conversation, byte_length: length,
    })
    if (insertError) {
      await r2.send(new DeleteObjectCommand({ Bucket: bucket, Key: key }))
      throw insertError
    }
    return Response.json({ key })
  } catch (error) {
    console.error('Voice request failed', error)
    return fail(500)
  }
})
