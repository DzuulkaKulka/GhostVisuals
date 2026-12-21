<?php
// GhostVisuals: configi w chmurze. POST ?a=save (body = JSON configu) -> {"code":"..."}; GET ?a=load&code=... -> JSON configu.
// Limity: nowy zapis 10 / 10 min i 60 / dobe na IP (duplikaty nie liczone), odczyt 120 / 10 min, pomylki kodu 30 / 10 min, zapisy ogolem 600 / godz.
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
header('X-Content-Type-Options: nosniff');
function out($c, $d, $retry = 0){ http_response_code($c); if ($retry > 0) header('Retry-After: '.$retry); echo json_encode($d); exit; }
try {
  $cfg = require __DIR__.'/config.php';
  $db = null;
  foreach ([$cfg['host'], '127.0.0.1'] as $h) {
    try { $db = new PDO("mysql:host=$h;dbname={$cfg['name']};charset=utf8mb4", $cfg['user'], $cfg['pass'], [PDO::ATTR_ERRMODE=>PDO::ERRMODE_EXCEPTION]); break; } catch (Exception $e) {}
  }
  if (!$db) out(503, ['error'=>'db']);
  $db->exec("CREATE TABLE IF NOT EXISTS gv_configs (code CHAR(8) PRIMARY KEY, body MEDIUMTEXT NOT NULL, hash CHAR(40) NOT NULL, created INT NOT NULL, INDEX(hash), INDEX(created)) CHARACTER SET utf8mb4");
  $db->exec("CREATE TABLE IF NOT EXISTS gv_rate (ip CHAR(40) NOT NULL, kind CHAR(1) NOT NULL, t INT NOT NULL, INDEX(ip,kind,t), INDEX(t)) CHARACTER SET utf8mb4");

  // Prawdziwy adres odwiedzajacego (za Cloudflare), tylko jako skrot z sola
  $raw = $_SERVER['HTTP_CF_CONNECTING_IP'] ?? ($_SERVER['REMOTE_ADDR'] ?? '');
  if (!filter_var($raw, FILTER_VALIDATE_IP)) $raw = $_SERVER['REMOTE_ADDR'] ?? '';
  $ip = sha1($raw.'|ghostvisuals-rl');
  $now = time();

  // Sprzatanie: stare wpisy limitow i configi starsze niz 180 dni (co setne zapytanie)
  if (random_int(1, 100) === 1) {
    $db->prepare('DELETE FROM gv_rate WHERE t<?')->execute([$now - 172800]);
    $db->prepare('DELETE FROM gv_configs WHERE created<?')->execute([$now - 15552000]);
  }

  // Zwraca liczbe zdarzen w oknie i ile sekund do zwolnienia miejsca
  function used($db, $ip, $kind, $window, $now) {
    $s = $db->prepare('SELECT COUNT(*), MIN(t) FROM gv_rate WHERE ip=? AND kind=? AND t>?');
    $s->execute([$ip, $kind, $now - $window]);
    $r = $s->fetch(PDO::FETCH_NUM);
    return [(int)$r[0], $r[1] ? max(1, (int)$r[1] + $window - $now) : 1];
  }
  function mark($db, $ip, $kind, $now) { $db->prepare('INSERT INTO gv_rate (ip,kind,t) VALUES (?,?,?)')->execute([$ip, $kind, $now]); }

  $a = $_GET['a'] ?? '';

  if ($a === 'save' && $_SERVER['REQUEST_METHOD'] === 'POST') {
    $body = file_get_contents('php://input', false, null, 0, 65537);
    if ($body === '' || strlen($body) > 65536) out(413, ['error'=>'size']);
    $j = json_decode($body, true);
    if (!is_array($j) || !(isset($j['modules']) || isset($j['appearance']) || isset($j['hud']))) out(400, ['error'=>'json']);
    $enc = json_encode($j, JSON_UNESCAPED_UNICODE);
    $h = sha1($enc);
    // Identyczny config ma ten sam kod i nie liczy sie do limitu
    $e = $db->prepare('SELECT code FROM gv_configs WHERE hash=? LIMIT 1'); $e->execute([$h]);
    $same = $e->fetchColumn();
    if ($same !== false) out(200, ['code'=>$same]);
    [$n10, $w10] = used($db, $ip, 's', 600, $now);
    if ($n10 >= 10) out(429, ['error'=>'limit', 'retry'=>$w10], $w10);
    [$nd, $wd] = used($db, $ip, 's', 86400, $now);
    if ($nd >= 60) out(429, ['error'=>'limit', 'retry'=>$wd], $wd);
    $g = $db->prepare('SELECT COUNT(*) FROM gv_rate WHERE kind=? AND t>?'); $g->execute(['s', $now - 3600]);
    if ((int)$g->fetchColumn() >= 600) out(429, ['error'=>'busy', 'retry'=>120], 120);
    mark($db, $ip, 's', $now);
    $alpha = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    for ($t=0; $t<5; $t++) {
      $code = ''; for ($i=0;$i<8;$i++) $code .= $alpha[random_int(0, strlen($alpha)-1)];
      try { $db->prepare('INSERT INTO gv_configs (code,body,hash,created) VALUES (?,?,?,?)')->execute([$code, $enc, $h, $now]); out(200, ['code'=>$code]); }
      catch (PDOException $ex) { if ($ex->getCode() !== '23000') throw $ex; }
    }
    out(500, ['error'=>'code']);
  }

  if ($a === 'load') {
    [$nl, $wl] = used($db, $ip, 'l', 600, $now);
    if ($nl >= 120) out(429, ['error'=>'limit', 'retry'=>$wl], $wl);
    [$nm, $wm] = used($db, $ip, 'm', 600, $now);
    if ($nm >= 30) out(429, ['error'=>'limit', 'retry'=>$wm], $wm);
    mark($db, $ip, 'l', $now);
    $code = strtoupper(preg_replace('/[^A-Za-z0-9]/', '', $_GET['code'] ?? ''));
    $s = $db->prepare('SELECT body FROM gv_configs WHERE code=?'); $s->execute([$code]);
    $b = $s->fetchColumn();
    if ($b === false) { mark($db, $ip, 'm', $now); out(404, ['error'=>'notfound']); }
    http_response_code(200); echo $b; exit;
  }
  out(400, ['error'=>'bad request']);
} catch (Throwable $e) { out(500, ['error'=>'server']); }
