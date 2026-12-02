// Conta APSO ↔ conta original do Minecraft (nick verificado ✓).
//
// Como funciona (o mesmo jeito que os servidores de Minecraft conferem contas originais):
//  1. O launcher avisa a Mojang que "entrou" num servidor com um serverId que começa com um código ligado
//     a esta conta APSO (o token da conta Microsoft NUNCA sai do PC da pessoa).
//  2. Esta função pergunta à Mojang (hasJoined) se aquele nick entrou com aquele serverId.
//  3. Se sim, o apelido APSO vira o nick do jogo, com ✓. Quem estava com esse apelido sem ser dono do nick
//     ganha um apelido com número no fim (o dono verificado tem prioridade).
//
// Publicar: painel do Supabase → Edge Functions → Deploy a new function → Via Editor →
// nome "link-minecraft" → colar este arquivo → Deploy. ("Verify JWT" ligado.)

import { createClient } from "npm:@supabase/supabase-js@2";

const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

async function sha256Hex(text: string): Promise<string> {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function dashed(id: string): string {
  return `${id.slice(0, 8)}-${id.slice(8, 12)}-${id.slice(12, 16)}-${id.slice(16, 20)}-${id.slice(20)}`;
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json(405, { error: "use POST" });
  const token = (req.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "");
  const admin = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
    auth: { persistSession: false },
  });

  // quem está pedindo (conta APSO logada)
  const { data: userData } = await admin.auth.getUser(token);
  const user = userData?.user;
  if (!user) return json(401, { error: "session" });

  let body: { mc_name?: string; server_id?: string };
  try {
    body = await req.json();
  } catch {
    return json(400, { error: "bad_request" });
  }
  const mcName = (body.mc_name ?? "").trim();
  const serverId = (body.server_id ?? "").trim();
  if (!/^[A-Za-z0-9_]{1,16}$/.test(mcName) || !/^[0-9a-f]{32}$/.test(serverId)) {
    return json(400, { error: "bad_request" });
  }
  // o serverId tem que ter sido feito para ESTA conta APSO (ninguém reaproveita o "join" de outra pessoa)
  const prefix = (await sha256Hex(user.id)).slice(0, 16);
  if (!serverId.startsWith(prefix)) return json(403, { error: "wrong_server_id" });

  // pergunta à Mojang
  const r = await fetch(
    `https://sessionserver.mojang.com/session/minecraft/hasJoined?username=${encodeURIComponent(mcName)}` +
      `&serverId=${serverId}`,
  );
  if (r.status !== 200) return json(403, { error: "not_verified" });
  const mc = await r.json() as { id: string; name: string };
  const uuid = dashed(mc.id);
  const name = mc.name; // grafia oficial (maiúsculas certas)

  // essa conta do Minecraft sai de qualquer outra conta APSO
  const unlink = await admin.from("profiles").update({ mc_uuid: null, mc_verified: false })
    .eq("mc_uuid", uuid).neq("id", user.id);
  if (unlink.error) return json(500, { error: "save", detail: unlink.error.message });

  // quem pegou o apelido sem ser dono do nick ganha um com número no fim
  const { data: same } = await admin.from("profiles").select("id, username").neq("id", user.id)
    .ilike("username", name.replace(/_/g, "\\_"));
  for (const p of same ?? []) {
    if (p.username.toLowerCase() !== name.toLowerCase()) continue;
    for (let i = 0; i < 50; i++) {
      const candidate = `${name.slice(0, 12)}_${Math.floor(100 + Math.random() * 900)}`;
      const { data: taken } = await admin.from("profiles").select("id").ilike("username", candidate.replace(/_/g, "\\_"));
      if (!taken || taken.length === 0) {
        await admin.from("profiles").update({ username: candidate, renamed_from: p.username }).eq("id", p.id);
        break;
      }
    }
  }

  const { error } = await admin.from("profiles")
    .update({ username: name, mc_name: name, mc_uuid: uuid, mc_verified: true, renamed_from: null })
    .eq("id", user.id);
  if (error) return json(500, { error: "save", detail: error.message });
  return json(200, { username: name, mc_uuid: uuid });
});
