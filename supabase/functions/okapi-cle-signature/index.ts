// Remet la clé de signature de l'APK au seul travail de compilation GitHub de la branche main.
// Aucun mot de passe partagé : GitHub prouve son identité par un jeton OIDC signé.
import { createClient } from "npm:@supabase/supabase-js@2";
import { createRemoteJWKSet, jwtVerify } from "npm:jose@5";

const DEPOT_ID = "1489799370"; // ruphinlibote120-spec/Okapi-Manager
const WORKFLOW = "/.github/workflows/android.yml@refs/heads/main";
const jwks = createRemoteJWKSet(new URL("https://token.actions.githubusercontent.com/.well-known/jwks"));

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json", "Cache-Control": "no-store" } });

Deno.serve(async (req) => {
  if (req.method !== "GET" && req.method !== "POST") return json({ error: "Méthode non permise" }, 405);
  try {
    const token = (req.headers.get("authorization") || "").replace(/^Bearer /, "");
    const { payload } = await jwtVerify(token, jwks, {
      issuer: "https://token.actions.githubusercontent.com",
      audience: "okapi-signature",
      algorithms: ["RS256"],
    });
    if (
      String(payload.repository_id) !== DEPOT_ID ||
      payload.ref !== "refs/heads/main" ||
      !["push", "workflow_dispatch"].includes(String(payload.event_name)) ||
      !String(payload.job_workflow_ref).endsWith(WORKFLOW)
    ) return json({ error: "Refusé" }, 403);
  } catch (_) {
    return json({ error: "Refusé" }, 401);
  }

  const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
    auth: { persistSession: false },
  }).schema("okapi");

  if (req.method === "POST") {
    // La première clé enregistrée reste : elle n'est jamais remplacée.
    const { keystore, mot_de_passe } = await req.json();
    if (typeof keystore !== "string" || typeof mot_de_passe !== "string" || keystore.length < 500 || mot_de_passe.length < 20) {
      return json({ error: "Clé invalide" }, 400);
    }
    const { error } = await db.from("cle_signature").insert({ id: 1, keystore, mot_de_passe });
    if (error && error.code !== "23505") return json({ error: "Enregistrement impossible" }, 500);
  }

  const { data, error } = await db.from("cle_signature").select("keystore,mot_de_passe").eq("id", 1).limit(1);
  if (error) {
    console.error("Lecture de la clé :", error.code, error.message);
    return json({ error: "Lecture impossible" }, 500);
  }
  if (!data || data.length === 0) return json({ error: "Aucune clé" }, 404);
  return json(data[0]);
});
