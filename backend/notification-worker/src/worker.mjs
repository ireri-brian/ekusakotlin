import { readFile } from 'node:fs/promises';
import { cert, getApps, initializeApp } from 'firebase-admin/app';
import { getMessaging } from 'firebase-admin/messaging';

const projectUrl = required('SUPABASE_URL').replace(/\/$/, '');
const serviceRoleKey = required('SUPABASE_SERVICE_ROLE_KEY');
const pollDelayMs = Number.parseInt(process.env.NOTIFICATION_POLL_INTERVAL_MS ?? '5000', 10);
const batchSize = Number.parseInt(process.env.NOTIFICATION_BATCH_SIZE ?? '100', 10);
const serviceAccount = await readServiceAccount();

if (getApps().length === 0) {
  initializeApp({ credential: cert(serviceAccount), projectId: serviceAccount.project_id });
}

let stopping = false;
process.on('SIGINT', () => { stopping = true; });
process.on('SIGTERM', () => { stopping = true; });

while (!stopping) {
  try {
    const deliveries = await callRpc('claim_notification_push_deliveries', { batch_size: batchSize });
    if (!Array.isArray(deliveries)) throw new Error('Supabase returned an unexpected notification batch.');
    if (deliveries.length === 0) {
      await wait(pollDelayMs);
      continue;
    }

    const messages = deliveries.map((delivery) => ({
      fid: delivery.installation_id,
      notification: {
        title: delivery.notification_title,
        body: delivery.notification_body,
      },
      data: {
        notification_id: delivery.notification_id,
        title: delivery.notification_title,
        body: delivery.notification_body,
        resource_type: delivery.resource_type ?? '',
        resource_id: delivery.resource_id ?? '',
      },
      android: {
        priority: 'normal',
        notification: { channelId: 'ekusa_general' },
      },
    }));

    try {
      const result = await getMessaging().sendEach(messages);
      for (let index = 0; index < deliveries.length; index += 1) {
        const response = result.responses[index];
        await complete(deliveries[index].delivery_id, response.success, response.success ? null : response.error?.code);
      }
      process.stdout.write(`Processed ${deliveries.length} push deliveries (${result.successCount} sent, ${result.failureCount} failed).\n`);
    } catch (error) {
      for (const delivery of deliveries) {
        await complete(delivery.delivery_id, false, error?.code ?? 'fcm-send-error');
      }
      process.stderr.write(`FCM batch failed; deliveries were queued for retry (${error?.code ?? 'unknown'}).\n`);
    }
  } catch (error) {
    process.stderr.write(`Notification worker poll failed (${error?.message ?? 'unknown'}).\n`);
    await wait(pollDelayMs);
  }
}

function required(name) {
  const value = process.env[name]?.trim();
  if (!value) throw new Error(`Missing required environment value: ${name}`);
  return value;
}

async function readServiceAccount() {
  const inline = process.env.FCM_SERVICE_ACCOUNT_JSON?.trim();
  if (inline) return JSON.parse(inline);
  const path = required('FCM_SERVICE_ACCOUNT_FILE');
  return JSON.parse(await readFile(path, 'utf8'));
}

async function callRpc(functionName, body) {
  const response = await fetch(`${projectUrl}/rest/v1/rpc/${functionName}`, {
    method: 'POST',
    headers: {
      apikey: serviceRoleKey,
      authorization: `Bearer ${serviceRoleKey}`,
      'content-type': 'application/json',
    },
    body: JSON.stringify(body),
  });
  if (!response.ok) throw new Error(`Supabase RPC ${functionName} failed (${response.status}).`);
  const responseText = await response.text();
  return responseText ? JSON.parse(responseText) : null;
}

async function complete(deliveryId, delivered, failure) {
  await callRpc('complete_notification_push_delivery', {
    target_delivery: deliveryId,
    was_delivered: delivered,
    failure_text: failure,
  });
}

function wait(milliseconds) {
  return new Promise((resolve) => setTimeout(resolve, milliseconds));
}
