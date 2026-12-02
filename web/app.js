(function () {
  "use strict";

  var CLAVE = "streamflix_perfil";
  var CACHE_POSTERS = {};
  var perfil = leerPerfil();
  var temporizadorToast = null;
  var sesionValidada = false;

  var $ = function (id) { return document.getElementById(id); };

  function leerPerfil() {
    try {
      var dato = localStorage.getItem(CLAVE);
      var objeto = dato ? JSON.parse(dato) : null;
      return objeto && objeto.id ? objeto : null;
    } catch (error) {
      localStorage.removeItem(CLAVE);
      return null;
    }
  }

  function esc(valor) {
    return String(valor == null ? "" : valor).replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
    });
  }

  function post(ruta, datos) {
    var cuerpo = Object.keys(datos).map(function (clave) {
      return encodeURIComponent(clave) + "=" + encodeURIComponent(datos[clave]);
    }).join("&");
    return fetch(ruta, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded; charset=utf-8" },
      body: cuerpo
    }).then(function (respuesta) {
      return respuesta.json().then(function (json) {
        if (!respuesta.ok || json.error) throw new Error(json.error || "Error en el servidor");
        return json;
      });
    });
  }

  function get(ruta, datos) {
    var consulta = Object.keys(datos || {}).map(function (clave) {
      return encodeURIComponent(clave) + "=" + encodeURIComponent(datos[clave]);
    }).join("&");
    return fetch(consulta ? ruta + "?" + consulta : ruta).then(function (respuesta) {
      return respuesta.json().then(function (json) {
        if (!respuesta.ok || json.error) throw new Error(json.error || "Error en el servidor");
        return json;
      });
    });
  }

  function ir(destino) {
    var objetivo = destino.charAt(0) === "#" ? destino : "#" + destino;
    if (location.hash === objetivo) renderizar();
    else location.hash = objetivo;
  }

  function rutaActual() {
    var ruta = location.hash.replace(/^#/, "") || "/";
    if (ruta.charAt(0) !== "/") ruta = "/" + ruta;
    var consulta = ruta.indexOf("?");
    return consulta < 0 ? ruta : ruta.substring(0, consulta);
  }

  function parametrosRuta() {
    var ruta = location.hash.replace(/^#/, "") || "";
    var consulta = ruta.indexOf("?");
    if (consulta < 0) return {};
    var salida = {};
    ruta.substring(consulta + 1).split("&").forEach(function (parte) {
      if (!parte) return;
      var igual = parte.indexOf("=");
      var clave = decodeURIComponent(igual < 0 ? parte : parte.substring(0, igual));
      salida[clave] = decodeURIComponent(igual < 0 ? "" : parte.substring(igual + 1));
    });
    return salida;
  }

  function toast(mensaje, tipo) {
    var caja = $("toast");
    caja.textContent = mensaje;
    caja.className = "toast " + (tipo === "error" ? "error" : "ok");
    caja.hidden = false;
    clearTimeout(temporizadorToast);
    temporizadorToast = setTimeout(function () { caja.hidden = true; }, 4500);
  }

  function esApta(pelicula, edad) {
    var anos = Number(edad);
    if (anos < 13) return pelicula.clasificacion === "G" || pelicula.clasificacion === "PG";
    if (anos < 17) return pelicula.clasificacion !== "R" && pelicula.clasificacion !== "NC_17";
    return true;
  }

  function formatoGenero(genero) {
    var mapa = {
      ANIMACION: "Animacion",
      ACCION: "Accion",
      COMEDIA_FAMILIAR: "Comedia Familiar",
      DRAMA: "Drama",
      TERROR: "Terror",
      CIENCIA_FICCION: "Ciencia Ficcion",
      AVENTURA: "Aventura"
    };
    return mapa[String(genero || "")] || String(genero || "");
  }

  function formatoClasificacion(clasif) {
    return String(clasif || "").replace("_", "-");
  }

  function textoVisual(valor) {
    return String(valor == null ? "" : valor)
      .replace(/\bEspanol\b/g, "Espa\u00f1ol")
      .replace(/\bespanol\b/g, "espa\u00f1ol")
      .replace(/\bEspana\b/g, "Espa\u00f1a")
      .replace(/\banos\b/g, "a\u00f1os")
      .replace(/\banio\b/g, "a\u00f1o")
      .replace(/\bAnio\b/g, "A\u00f1o")
      .replace(/\bnino\b/g, "ni\u00f1o")
      .replace(/\bNino\b/g, "Ni\u00f1o");
  }

  function color(id) {
    var colores = ["#e50914", "#2e7d32", "#1565c0", "#6a1b9a", "#ef6c00", "#00838f"];
    return colores[Math.abs(Number(id)) % colores.length];
  }

  function iconoSvg(tipo) {
    if (tipo === "estrella") {
      return '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M12 2.5l2.9 6 6.6.9-4.8 4.6 1.2 6.5L12 17.3 6.1 20.5l1.2-6.5L2.5 9.4l6.6-.9z"/></svg>';
    }
    if (tipo === "ojo") {
      return '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path fill="none" stroke="currentColor" stroke-width="2" d="M2 12s3.8-6.5 10-6.5S22 12 22 12s-3.8 6.5-10 6.5S2 12 2 12z"/><circle cx="12" cy="12" r="3" fill="currentColor"/></svg>';
    }
    if (tipo === "lista") {
      return '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" d="M12 5v14M5 12h14"/></svg>';
    }
    if (tipo === "check") {
      return '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" d="M5 13l4 4L19 7"/></svg>';
    }
    if (tipo === "izq") {
      return '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" d="M15 6l-6 6 6 6"/></svg>';
    }
    if (tipo === "der") {
      return '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" d="M9 6l6 6-6 6"/></svg>';
    }
    if (tipo === "ia") {
      return '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" d="M12 3v4M12 17v4M4.9 6.5l3.5 2M15.6 15.5l3.5 2M4.9 17.5l3.5-2M15.6 8.5l3.5-2"/><circle cx="12" cy="12" r="3" fill="currentColor"/></svg>';
    }
    return '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><polygon fill="currentColor" points="7,5 19,12 7,19"/></svg>';
  }

  /* Paletas y tematicas dedicadas para cada una de las 19 peliculas */
  var TEMAS_PELICULA = {
    1: { c1: "#1d6fb8", c2: "#0d1b4c", acento: "#f6c431", brillo: "#38bdf8", tag: "TOYS COME TO LIFE" },
    2: { c1: "#9d174d", c2: "#111827", acento: "#fde047", brillo: "#f472b6", tag: "WISH GRANTED" },
    3: { c1: "#065f46", c2: "#071a12", acento: "#34d399", brillo: "#fbbf24", tag: "JUNGLE ADVENTURE" },
    4: { c1: "#9f1239", c2: "#0c0a09", acento: "#f5f5f4", brillo: "#fb7185", tag: "RUNWAY EDITION" },
    5: { c1: "#1e3a8a", c2: "#0f172a", acento: "#38bdf8", brillo: "#facc15", tag: "NAVY NANNY" },
    6: { c1: "#c2410c", c2: "#3b0764", acento: "#fbbf24", brillo: "#fb923c", tag: "WOODY ROUNDUP" },
    7: { c1: "#b91c1c", c2: "#141414", acento: "#fb923c", brillo: "#fde047", tag: "HERO PROTOCOL" },
    8: { c1: "#9a3412", c2: "#0f172a", acento: "#f97316", brillo: "#fef08a", tag: "FAULT LINE" },
    9: { c1: "#1e293b", c2: "#050507", acento: "#cbd5e1", brillo: "#fca5a5", tag: "WARREN FILES" },
    10: { c1: "#155e75", c2: "#090d16", acento: "#a5f3fc", brillo: "#67e8f9", tag: "FIRST CONTACT" },
    11: { c1: "#1e3a5f", c2: "#090d12", acento: "#93c5fd", brillo: "#f59e0b", tag: "FRONTIER SURVIVAL" },
    12: { c1: "#0f766e", c2: "#0a192f", acento: "#eab308", brillo: "#fde68a", tag: "TREASURE MAP" },
    13: { c1: "#a21caf", c2: "#1e1b4b", acento: "#fbbf24", brillo: "#f472b6", tag: "GREAT ESCAPE" },
    14: { c1: "#5b21b6", c2: "#0f172a", acento: "#facc15", brillo: "#fb7185", tag: "CARNIVAL NIGHT" },
    15: { c1: "#1e293b", c2: "#020617", acento: "#e11d48", brillo: "#e2e8f0", tag: "NEO NOIR" },
    16: { c1: "#1d4ed8", c2: "#18181b", acento: "#22d3ee", brillo: "#f97316", tag: "NITROUS DRIFT" },
    17: { c1: "#172554", c2: "#020617", acento: "#fde047", brillo: "#bae6fd", tag: "BELIEVE" },
    18: { c1: "#ea580c", c2: "#1e293b", acento: "#fde047", brillo: "#38bdf8", tag: "HOUSE OF TWELVE" },
    19: { c1: "#713f12", c2: "#121212", acento: "#facc15", brillo: "#fde047", tag: "KAHNDAQ" },
    20: { c1: "#0284c7", c2: "#082f49", acento: "#fb923c", brillo: "#7dd3fc", tag: "JUST KEEP SWIMMING" },
    21: { c1: "#4d7c0f", c2: "#1a2e05", acento: "#bef264", brillo: "#fde047", tag: "FAIRY TALE" },
    22: { c1: "#c2410c", c2: "#2e1065", acento: "#fbbf24", brillo: "#f472b6", tag: "REMEMBER ME" },
    23: { c1: "#be123c", c2: "#0f172a", acento: "#38bdf8", brillo: "#f43f5e", tag: "SPIDER-VERSE" },
    24: { c1: "#1e1b4b", c2: "#09090b", acento: "#e11d48", brillo: "#a855f7", tag: "BABA YAGA" },
    25: { c1: "#c2410c", c2: "#1c1917", acento: "#fb923c", brillo: "#fde047", tag: "FURY ROAD" },
    26: { c1: "#0369a1", c2: "#111827", acento: "#f59e0b", brillo: "#38bdf8", tag: "MACH 10" },
    27: { c1: "#78350f", c2: "#0c0a09", acento: "#fbbf24", brillo: "#f97316", tag: "ARENA" },
    28: { c1: "#991b1b", c2: "#14532d", acento: "#fde047", brillo: "#f87171", tag: "HOLIDAY CLASSIC" },
    29: { c1: "#1d4ed8", c2: "#1e1b4b", acento: "#eab308", brillo: "#60a5fa", tag: "HISTORY ALIVE" },
    30: { c1: "#1d4ed8", c2: "#451a03", acento: "#ef4444", brillo: "#fde047", tag: "LONDON BEAR" },
    31: { c1: "#0369a1", c2: "#1e293b", acento: "#f8fafc", brillo: "#38bdf8", tag: "LIFE IS A BOX" },
    32: { c1: "#334155", c2: "#090d16", acento: "#f59e0b", brillo: "#94a3b8", tag: "HOPE RISING" },
    33: { c1: "#064e3b", c2: "#09090b", acento: "#34d399", brillo: "#e2e8f0", tag: "SEOUL DRAMA" },
    34: { c1: "#1e293b", c2: "#050505", acento: "#ef4444", brillo: "#cbd5e1", tag: "SILENCE" },
    35: { c1: "#312e81", c2: "#050507", acento: "#a855f7", brillo: "#e2e8f0", tag: "SUNKEN PLACE" },
    36: { c1: "#0f172a", c2: "#020617", acento: "#f59e0b", brillo: "#bae6fd", tag: "EVENT HORIZON" },
    37: { c1: "#1e3a5f", c2: "#090d16", acento: "#ef4444", brillo: "#93c5fd", tag: "DREAM HEIST" },
    38: { c1: "#064e3b", c2: "#020617", acento: "#22c55e", brillo: "#86efac", tag: "THE CODE" },
    39: { c1: "#991b1b", c2: "#14532d", acento: "#facc15", brillo: "#fb923c", tag: "ISLA NUBLAR" }
  };

  function temaPelicula(pelicula) {
    var id = Number(pelicula && pelicula.id);
    if (TEMAS_PELICULA[id]) return TEMAS_PELICULA[id];

    var paletasGenero = {
      ANIMACION: { c1: "#c2410c", c2: "#3b0764", acento: "#ffd166", brillo: "#fb923c", tag: "ANIMACION" },
      ACCION: { c1: "#991b1b", c2: "#111111", acento: "#ffba08", brillo: "#f87171", tag: "ACCION" },
      COMEDIA_FAMILIAR: { c1: "#0369a1", c2: "#0f172a", acento: "#ffd166", brillo: "#38bdf8", tag: "FAMILIA" },
      DRAMA: { c1: "#7f1d1d", c2: "#18181b", acento: "#fb923c", brillo: "#fca5a5", tag: "DRAMA" },
      TERROR: { c1: "#312e81", c2: "#09090b", acento: "#c084fc", brillo: "#e879f9", tag: "TERROR" },
      CIENCIA_FICCION: { c1: "#164e63", c2: "#090d16", acento: "#67e8f9", brillo: "#38bdf8", tag: "SCI-FI" },
      AVENTURA: { c1: "#0f766e", c2: "#1e293b", acento: "#eab308", brillo: "#fde68a", tag: "AVENTURA" }
    };
    return paletasGenero[String(pelicula && pelicula.genero || "")] ||
      { c1: color(id), c2: "#141414", acento: "#ff6b73", brillo: "#ffffff", tag: "STREAMFLIX" };
  }

  function partirTitulo(texto, limite) {
    var palabras = String(texto || "").split(" ");
    var lineas = [];
    var actual = "";
    for (var i = 0; i < palabras.length; i++) {
      var candidata = actual ? actual + " " + palabras[i] : palabras[i];
      if (candidata.length > limite && actual) {
        lineas.push(actual);
        actual = palabras[i];
      } else {
        actual = candidata;
      }
    }
    if (actual) lineas.push(actual);
    if (lineas.length > 3) {
      lineas = lineas.slice(0, 2).concat([lineas.slice(2).join(" ")]);
    }
    return lineas;
  }

  function artePelicula(pelicula, tema) {
    var id = Number(pelicula && pelicula.id);
    var ac = tema.acento;
    var br = tema.brillo;

    if (id === 1) {
      /* Toy Story: nubes de habitacion + estrella de sheriff + cohete espacial */
      return '<g opacity="0.22" fill="#ffffff">' +
        '<path d="M25 135c14-18 42-18 56 0 12-6 26 2 28 16H12c2-12 7-18 13-16z"/>' +
        '<path d="M280 112c16-20 46-20 62 0 14-8 30 2 32 18H264c2-14 8-20 16-18z"/>' +
        '<path d="M150 92c12-14 34-14 46 0 10-5 22 2 24 12H140c2-9 5-14 10-12z"/></g>' +
        '<polygon points="150,175 168,225 220,225 178,256 194,306 150,275 106,306 122,256 80,225 132,225" fill="' + ac + '" opacity="0.92"/>' +
        '<circle cx="150" cy="175" r="7" fill="' + ac + '"/><circle cx="220" cy="225" r="7" fill="' + ac + '"/>' +
        '<circle cx="80" cy="225" r="7" fill="' + ac + '"/><circle cx="194" cy="306" r="7" fill="' + ac + '"/>' +
        '<circle cx="106" cy="306" r="7" fill="' + ac + '"/>' +
        '<g transform="translate(268 232) rotate(-25)">' +
        '<ellipse cx="0" cy="0" rx="28" ry="62" fill="#f8fafc" opacity="0.95"/>' +
        '<path d="M-28 24 L-48 56 L-18 46 Z" fill="#e50914"/><path d="M28 24 L48 56 L18 46 Z" fill="#e50914"/>' +
        '<circle cx="0" cy="-14" r="13" fill="' + br + '"/><path d="M-16 62 L0 94 L16 62 Z" fill="' + ac + '"/></g>';
    }
    if (id === 2) {
      /* Big: teclado gigante iluminado y cielo nocturno de Nueva York */
      return '<g fill="#0b1220" opacity="0.55">' +
        '<rect x="36" y="130" width="38" height="150"/><rect x="82" y="105" width="46" height="175"/>' +
        '<rect x="138" y="140" width="36" height="140"/><rect x="184" y="96" width="52" height="184"/>' +
        '<rect x="246" y="125" width="44" height="155"/><rect x="300" y="145" width="54" height="135"/></g>' +
        '<circle cx="200" cy="190" r="88" fill="none" stroke="' + ac + '" stroke-width="3" opacity="0.45"/>' +
        '<g transform="translate(46 250)">' +
        '<rect x="0" y="0" width="308" height="82" rx="6" fill="#f8fafc" opacity="0.95"/>' +
        '<line x1="44" y1="0" x2="44" y2="82" stroke="#cbd5e1" stroke-width="2"/>' +
        '<line x1="88" y1="0" x2="88" y2="82" stroke="#cbd5e1" stroke-width="2"/>' +
        '<line x1="132" y1="0" x2="132" y2="82" stroke="#cbd5e1" stroke-width="2"/>' +
        '<line x1="176" y1="0" x2="176" y2="82" stroke="#cbd5e1" stroke-width="2"/>' +
        '<line x1="220" y1="0" x2="220" y2="82" stroke="#cbd5e1" stroke-width="2"/>' +
        '<line x1="264" y1="0" x2="264" y2="82" stroke="#cbd5e1" stroke-width="2"/>' +
        '<rect x="134" y="2" width="40" height="78" fill="' + ac + '" opacity="0.65"/>' +
        '<rect x="30" y="0" width="26" height="48" rx="3" fill="#0f172a"/>' +
        '<rect x="74" y="0" width="26" height="48" rx="3" fill="#0f172a"/>' +
        '<rect x="162" y="0" width="26" height="48" rx="3" fill="#0f172a"/>' +
        '<rect x="206" y="0" width="26" height="48" rx="3" fill="#0f172a"/>' +
        '<rect x="250" y="0" width="26" height="48" rx="3" fill="#0f172a"/></g>';
    }
    if (id === 3) {
      /* Jumanji: hojas de selva + joya esmeralda del jaguar */
      return '<g fill="#064e3b" opacity="0.8">' +
        '<path d="M0 140 Q95 160 135 250 Q55 245 0 210 Z"/>' +
        '<path d="M400 130 Q300 155 260 245 Q340 242 400 205 Z"/>' +
        '<path d="M20 340 Q110 265 170 295 Q110 355 30 375 Z"/>' +
        '<path d="M380 340 Q290 265 230 295 Q290 355 370 375 Z"/></g>' +
        '<circle cx="200" cy="230" r="95" fill="none" stroke="' + br + '" stroke-width="3" stroke-dasharray="10 8" opacity="0.65"/>' +
        '<polygon points="200,130 278,195 246,315 154,315 122,195" fill="' + ac + '" opacity="0.92"/>' +
        '<polygon points="200,152 252,200 230,295 170,295 148,200" fill="#a7f3d0" opacity="0.65"/>' +
        '<polygon points="200,175 224,225 200,275 176,225" fill="#ffffff" opacity="0.7"/>';
    }
    if (id === 4) {
      /* The Devil Wears Prada: iconico tacon rojo y tridente de alta costura */
      return '<circle cx="200" cy="220" r="112" fill="none" stroke="' + ac + '" stroke-width="1.5" opacity="0.3"/>' +
        '<circle cx="200" cy="220" r="82" fill="none" stroke="' + br + '" stroke-width="1.5" opacity="0.4"/>' +
        '<path d="M125 280 C165 280 205 240 250 165 L278 165 L235 285 L235 335 L220 335 L215 265 C180 295 148 310 112 308 Z" fill="#e11d48"/>' +
        '<path d="M250 165 L258 118 M264 165 L270 110 M278 165 L286 118" stroke="' + ac + '" stroke-width="4" stroke-linecap="round"/>' +
        '<polygon points="258,108 270,94 282,108" fill="' + ac + '"/>' +
        '<path d="M112 308 L235 335" stroke="' + br + '" stroke-width="3" opacity="0.6"/>';
    }
    if (id === 5) {
      /* The Pacifier: escudo tactico y chupete */
      return '<path d="M200 118 L305 156 V238 C305 298 252 342 200 360 C148 342 95 298 95 238 V156 Z" fill="#1e293b" stroke="' + ac + '" stroke-width="5"/>' +
        '<path d="M200 138 L285 168 V236 C285 284 242 320 200 336 C158 320 115 284 115 236 V168 Z" fill="#0f172a"/>' +
        '<circle cx="200" cy="242" r="36" fill="none" stroke="' + br + '" stroke-width="8"/>' +
        '<rect x="164" y="212" width="72" height="22" rx="11" fill="' + ac + '"/>' +
        '<ellipse cx="200" cy="186" rx="18" ry="26" fill="' + br + '" opacity="0.92"/>';
    }
    if (id === 6) {
      /* Toy Story 2: sombrero vaquero, lazo dorado y estrella */
      return '<ellipse cx="200" cy="240" rx="124" ry="52" fill="none" stroke="' + ac + '" stroke-width="6" stroke-dasharray="14 6" opacity="0.82"/>' +
        '<path d="M90 215 Q200 250 310 215 Q265 182 246 182 L236 128 Q200 144 164 128 L154 182 Q135 182 90 215 Z" fill="#7c2d12" stroke="' + ac + '" stroke-width="4"/>' +
        '<polygon points="200,255 212,285 244,285 218,304 228,334 200,316 172,334 182,304 156,285 188,285" fill="' + ac + '"/>';
    }
    if (id === 7) {
      /* The Incredibles: elipse dorada + emblema "i" heroico */
      return '<circle cx="200" cy="230" r="126" fill="none" stroke="' + ac + '" stroke-width="3" opacity="0.35"/>' +
        '<circle cx="200" cy="230" r="106" fill="none" stroke="' + br + '" stroke-width="2" opacity="0.5"/>' +
        '<ellipse cx="200" cy="230" rx="114" ry="74" transform="rotate(-14 200 230)" fill="#f97316" stroke="' + br + '" stroke-width="6"/>' +
        '<ellipse cx="200" cy="230" rx="92" ry="54" transform="rotate(-14 200 230)" fill="#141414"/>' +
        '<circle cx="206" cy="182" r="17" fill="' + br + '"/>' +
        '<path d="M188 214 L214 210 L204 282 L176 286 Z" fill="#ffffff"/>';
    }
    if (id === 8) {
      /* San Andreas: puente Golden Gate fracturado y grieta sismica */
      return '<path d="M30 260 L120 260 L120 135 L136 135 L136 260 L264 260 L264 148 L280 148 L280 260 L370 260" fill="none" stroke="' + ac + '" stroke-width="6"/>' +
        '<path d="M40 245 Q80 210 120 145 Q195 235 264 155 Q315 215 360 245" fill="none" stroke="' + br + '" stroke-width="3" opacity="0.8"/>' +
        '<polygon points="150,275 210,275 182,315 225,355 170,355 190,320" fill="' + br + '" opacity="0.9"/>' +
        '<polygon points="220,90 250,90 195,245 145,245" fill="' + br + '" opacity="0.18"/>';
    }
    if (id === 9) {
      /* The Conjuring: luna fantasmal, casa sombria y arbol retorcido */
      return '<circle cx="252" cy="162" r="56" fill="' + ac + '" opacity="0.88"/>' +
        '<circle cx="252" cy="162" r="78" fill="' + ac + '" opacity="0.16"/>' +
        '<path d="M85 320 L85 230 L145 185 L205 230 L205 320 Z" fill="#090d16" stroke="' + br + '" stroke-width="2"/>' +
        '<rect x="115" y="245" width="18" height="24" fill="' + br + '" opacity="0.8"/>' +
        '<rect x="155" y="245" width="18" height="24" fill="' + br + '" opacity="0.5"/>' +
        '<path d="M295 340 Q285 260 310 190 M300 245 L255 215 M304 225 L345 198 M296 270 L260 268" stroke="#090d16" stroke-width="8" stroke-linecap="round" fill="none"/>';
    }
    if (id === 10) {
      /* Arrival: monolito oval flotante + logograma circular Heptapodo */
      return '<ellipse cx="200" cy="215" rx="64" ry="122" fill="#090d16" stroke="' + ac + '" stroke-width="2.5" opacity="0.95"/>' +
        '<circle cx="200" cy="215" r="96" fill="none" stroke="' + br + '" stroke-width="10" stroke-dasharray="45 12 18 8 60 15" opacity="0.78"/>' +
        '<circle cx="200" cy="215" r="84" fill="none" stroke="' + ac + '" stroke-width="3" stroke-dasharray="20 14 55 10" opacity="0.65"/>' +
        '<path d="M0 335 Q120 295 220 330 T400 320 L400 380 L0 380 Z" fill="#0f172a" opacity="0.8"/>';
    }
    if (id === 11) {
      /* The Revenant: montanas nevadas + tres zarpazos de oso */
      return '<polygon points="10,330 110,165 200,330" fill="#1e293b" opacity="0.9"/>' +
        '<polygon points="140,330 255,140 385,330" fill="#0f172a" opacity="0.92"/>' +
        '<polygon points="255,140 222,195 255,182 288,198" fill="#e2e8f0" opacity="0.9"/>' +
        '<path d="M125 140 Q180 215 245 315" stroke="' + br + '" stroke-width="10" stroke-linecap="round" fill="none"/>' +
        '<path d="M162 125 Q218 200 282 300" stroke="' + ac + '" stroke-width="10" stroke-linecap="round" fill="none"/>' +
        '<path d="M198 135 Q252 210 316 308" stroke="' + br + '" stroke-width="10" stroke-linecap="round" fill="none"/>';
    }
    if (id === 12) {
      /* The Goonies: calavera pirata, espadas cruzadas y moneda doblon */
      return '<line x1="115" y1="145" x2="285" y2="305" stroke="' + br + '" stroke-width="10" stroke-linecap="round"/>' +
        '<line x1="285" y1="145" x2="115" y2="305" stroke="' + br + '" stroke-width="10" stroke-linecap="round"/>' +
        '<circle cx="200" cy="210" r="60" fill="' + ac + '"/>' +
        '<rect x="172" y="250" width="56" height="36" rx="8" fill="' + ac + '"/>' +
        '<circle cx="178" cy="206" r="13" fill="#0a192f"/><circle cx="222" cy="206" r="13" fill="#0a192f"/>' +
        '<polygon points="200,224 190,242 210,242" fill="#0a192f"/>' +
        '<circle cx="315" cy="145" r="24" fill="none" stroke="' + br + '" stroke-width="4" stroke-dasharray="6 4"/>';
    }
    if (id === 13) {
      /* Toy Story 3: cubos de juguete + globos de colores */
      return '<g opacity="0.92">' +
        '<circle cx="130" cy="160" r="32" fill="#fb7185"/><circle cx="205" cy="135" r="36" fill="#38bdf8"/>' +
        '<circle cx="272" cy="168" r="30" fill="' + ac + '"/>' +
        '<path d="M130 192 L160 250 M205 171 L200 250 M272 198 L235 250" stroke="#e2e8f0" stroke-width="2"/>' +
        '<rect x="118" y="246" width="76" height="76" rx="10" fill="#2563eb" stroke="#ffffff" stroke-width="3"/>' +
        '<rect x="206" y="246" width="76" height="76" rx="10" fill="#e11d48" stroke="#ffffff" stroke-width="3"/>' +
        '<text x="156" y="298" text-anchor="middle" font-family="Arial, sans-serif" font-size="38" font-weight="900" fill="#ffffff">T</text>' +
        '<text x="244" y="298" text-anchor="middle" font-family="Arial, sans-serif" font-size="38" font-weight="900" fill="#ffffff">3</text></g>';
    }
    if (id === 14) {
      /* Toy Story 4: rueda de la fortuna iluminada en el carnaval */
      return '<circle cx="200" cy="215" r="96" fill="none" stroke="' + ac + '" stroke-width="6"/>' +
        '<circle cx="200" cy="215" r="76" fill="none" stroke="' + br + '" stroke-width="2.5" stroke-dasharray="8 8"/>' +
        '<line x1="200" y1="119" x2="200" y2="311" stroke="#ffffff" stroke-width="2" opacity="0.55"/>' +
        '<line x1="104" y1="215" x2="296" y2="215" stroke="#ffffff" stroke-width="2" opacity="0.55"/>' +
        '<line x1="132" y1="147" x2="268" y2="283" stroke="#ffffff" stroke-width="2" opacity="0.55"/>' +
        '<line x1="268" y1="147" x2="132" y2="283" stroke="#ffffff" stroke-width="2" opacity="0.55"/>' +
        '<path d="M148 338 L200 215 L252 338" fill="none" stroke="' + ac + '" stroke-width="6" stroke-linecap="round"/>' +
        '<circle cx="200" cy="119" r="10" fill="' + br + '"/><circle cx="296" cy="215" r="10" fill="' + ac + '"/>' +
        '<circle cx="104" cy="215" r="10" fill="' + ac + '"/><circle cx="200" cy="215" r="16" fill="' + br + '"/>';
    }
    if (id === 15) {
      /* Max Payne: ciudad noir nevada y alas carmesi Valkyrie */
      return '<g fill="#0f172a" opacity="0.88">' +
        '<rect x="30" y="170" width="46" height="170"/><rect x="86" y="135" width="54" height="205"/>' +
        '<rect x="260" y="145" width="50" height="195"/><rect x="320" y="180" width="50" height="160"/></g>' +
        '<path d="M200 185 C155 125 90 130 62 182 C108 190 140 220 182 275 L200 325 L218 275 C260 220 292 190 338 182 C310 130 245 125 200 185 Z" fill="' + ac + '" opacity="0.92"/>' +
        '<circle cx="120" cy="120" r="3" fill="' + br + '"/><circle cx="290" cy="112" r="3" fill="' + br + '"/>' +
        '<circle cx="170" cy="285" r="3" fill="' + br + '"/><circle cx="245" cy="260" r="3" fill="' + br + '"/>';
    }
    if (id === 16) {
      /* Fast & Furious: tacometro RPM y franjas de carrera */
      return '<rect x="166" y="100" width="24" height="260" fill="' + ac + '" opacity="0.22"/>' +
        '<rect x="210" y="100" width="24" height="260" fill="' + br + '" opacity="0.22"/>' +
        '<circle cx="200" cy="225" r="98" fill="#09090b" stroke="' + ac + '" stroke-width="6"/>' +
        '<path d="M126 268 A86 86 0 1 1 274 268" fill="none" stroke="' + br + '" stroke-width="8" stroke-dasharray="14 6"/>' +
        '<line x1="200" y1="225" x2="262" y2="165" stroke="#e50914" stroke-width="7" stroke-linecap="round"/>' +
        '<circle cx="200" cy="225" r="14" fill="#ffffff"/>';
    }
    if (id === 17) {
      /* The Polar Express: haz de luz del tren sobre pinos nevados */
      return '<polygon points="200,195 385,115 385,295" fill="' + ac + '" opacity="0.24"/>' +
        '<rect x="75" y="185" width="150" height="84" rx="12" fill="#0f172a" stroke="' + ac + '" stroke-width="3"/>' +
        '<rect x="92" y="145" width="44" height="44" rx="4" fill="#1e293b"/>' +
        '<rect x="165" y="148" width="26" height="40" fill="#1e293b"/>' +
        '<circle cx="222" cy="218" r="18" fill="' + ac + '"/>' +
        '<circle cx="105" cy="276" r="18" fill="#475569" stroke="' + ac + '" stroke-width="3"/>' +
        '<circle cx="152" cy="276" r="18" fill="#475569" stroke="' + ac + '" stroke-width="3"/>' +
        '<circle cx="198" cy="276" r="18" fill="#475569" stroke="' + ac + '" stroke-width="3"/>' +
        '<polygon points="310,115 316,133 335,133 320,144 326,162 310,151 294,162 300,144 285,133 304,133" fill="' + ac + '"/>';
    }
    if (id === 18) {
      /* Cheaper by the Dozen: casa familiar con 12 ventanas coloridas */
      return '<polygon points="75,205 200,120 325,205" fill="#9a3412" stroke="' + ac + '" stroke-width="4"/>' +
        '<rect x="95" y="205" width="210" height="128" rx="4" fill="#1e293b" stroke="#ffffff" stroke-width="2"/>' +
        '<rect x="115" y="220" width="32" height="28" rx="3" fill="' + ac + '"/>' +
        '<rect x="158" y="220" width="32" height="28" rx="3" fill="' + br + '"/>' +
        '<rect x="208" y="220" width="32" height="28" rx="3" fill="#fb7185"/>' +
        '<rect x="252" y="220" width="32" height="28" rx="3" fill="' + ac + '"/>' +
        '<rect x="115" y="262" width="32" height="28" rx="3" fill="' + br + '"/>' +
        '<rect x="158" y="262" width="32" height="28" rx="3" fill="#34d399"/>' +
        '<rect x="208" y="262" width="32" height="28" rx="3" fill="' + ac + '"/>' +
        '<rect x="252" y="262" width="32" height="28" rx="3" fill="' + br + '"/>';
    }
    if (id === 19) {
      /* Black Adam: rayo dorado de Kahndaq + piramide ancestral */
      return '<polygon points="30,335 200,165 370,335" fill="#09090b" opacity="0.72"/>' +
        '<circle cx="200" cy="225" r="108" fill="none" stroke="' + ac + '" stroke-width="2" opacity="0.45"/>' +
        '<polygon points="228,112 138,242 198,242 166,356 268,210 208,210" fill="' + ac + '"/>' +
        '<polygon points="220,126 156,232 204,232 180,330 252,218 202,218" fill="#fef9c3" opacity="0.8"/>';
    }

    /* Fallback por genero si se agrega una pelicula nueva */
    return '<circle cx="200" cy="220" r="82" fill="' + ac + '" opacity="0.8"/>' +
      '<circle cx="200" cy="220" r="118" fill="none" stroke="' + br + '" stroke-width="3" opacity="0.45"/>';
  }

  function posterSvg(pelicula) {
    var real = window.STREAMFLIX_POSTERS && window.STREAMFLIX_POSTERS[String(pelicula && pelicula.id)];
    if (real) return real;

    var clave = String(pelicula.id) + "|" + pelicula.titulo + "|" + pelicula.genero;
    if (CACHE_POSTERS[clave]) return CACHE_POSTERS[clave];

    var tema = temaPelicula(pelicula);
    var lineas = partirTitulo(pelicula.titulo, 15).slice(0, 3);
    var y = 442 - (lineas.length - 1) * 24;
    var tspans = lineas.map(function (linea, indice) {
      return '<tspan x="34" dy="' + (indice === 0 ? 0 : 44) + '">' + esc(linea) + "</tspan>";
    }).join("");

    var svg = '<svg xmlns="http://www.w3.org/2000/svg" width="400" height="600" viewBox="0 0 400 600">' +
      '<defs><linearGradient id="g1" x1="0" y1="0" x2="1" y2="1">' +
      '<stop offset="0" stop-color="' + tema.c1 + '"/><stop offset="1" stop-color="' + tema.c2 + '"/>' +
      '</linearGradient><radialGradient id="g2" cx="50%" cy="38%" r="58%">' +
      '<stop offset="0" stop-color="' + tema.brillo + '" stop-opacity="0.28"/>' +
      '<stop offset="1" stop-color="#000000" stop-opacity="0"/></radialGradient>' +
      '<linearGradient id="g3" x1="0" y1="0" x2="0" y2="1">' +
      '<stop offset="0" stop-color="#000000" stop-opacity="0"/>' +
      '<stop offset="0.55" stop-color="#000000" stop-opacity="0.35"/>' +
      '<stop offset="1" stop-color="#050505" stop-opacity="0.94"/></linearGradient></defs>' +
      '<rect width="400" height="600" fill="url(#g1)"/>' +
      '<rect width="400" height="600" fill="url(#g2)"/>' +
      artePelicula(pelicula, tema) +
      '<rect y="260" width="400" height="340" fill="url(#g3)"/>' +
      '<rect x="18" y="18" width="364" height="564" rx="12" fill="none" stroke="#ffffff" stroke-opacity="0.16" stroke-width="1.5"/>' +
      '<rect x="34" y="34" width="154" height="24" rx="12" fill="#000000" fill-opacity="0.45"/>' +
      '<text x="48" y="50" font-family="Arial, sans-serif" font-size="10" font-weight="700" letter-spacing="1.6" fill="#f8fafc">' + esc(tema.tag) + '</text>' +
      '<text x="34" y="' + y + '" font-family="Arial, sans-serif" font-size="38" font-weight="900" fill="#ffffff">' + tspans + "</text>" +
      '<rect x="34" y="530" width="68" height="26" rx="4" fill="#e50914"/>' +
      '<text x="68" y="548" text-anchor="middle" font-family="Arial, sans-serif" font-size="12" font-weight="800" fill="#ffffff">' + esc(formatoClasificacion(pelicula.clasificacion)) + "</text>" +
      '<text x="114" y="548" font-family="Arial, sans-serif" font-size="12" font-weight="700" fill="#e2e8f0">' + esc(formatoGenero(pelicula.genero).toUpperCase()) + " / " + esc(pelicula.anio) + "</text>" +
      "</svg>";

    var uri = "data:image/svg+xml;charset=utf-8," + encodeURIComponent(svg);
    CACHE_POSTERS[clave] = uri;
    return uri;
  }

  function esqueleto(cantidad) {
    var html = '<section class="bloque"><div class="fila-cabecera"><h3>Cargando catalogo...</h3></div>';
    html += '<div class="tarjetas">';
    for (var i = 0; i < cantidad; i++) {
      html += '<div class="tarjeta skeleton"><div class="poster"></div><div class="pie-tarjeta"></div></div>';
    }
    return html + "</div></section>";
  }

  function conSkeleton(vista, promesa, dibujar, reintentar) {
    vista.innerHTML = esqueleto(8);
    promesa.then(function (datos) {
      vista.innerHTML = "";
      dibujar(datos);
    }).catch(function (error) {
      vista.innerHTML =
        '<section class="estado-error">' +
        "<h2>No se pudo cargar la vista</h2>" +
        "<p>" + esc(error.message) + "</p>" +
        '<button id="btn-reintentar" class="boton-principal" type="button">Reintentar</button>' +
        "</section>";
      if (reintentar) {
        $("btn-reintentar").addEventListener("click", reintentar);
      } else {
        $("btn-reintentar").addEventListener("click", renderizar);
      }
      toast(error.message, "error");
    });
  }

  function tarjetaHtml(pelicula, indice, top) {
    var numero = top ? '<span class="top-numero">' + (indice + 1) + "</span>" : "";
    var clase = top ? "tarjeta top-card" : "tarjeta";
    var tema = temaPelicula(pelicula);
    var rating = Number(pelicula.promedio || 0).toFixed(2);
    return '<article class="' + clase + '" data-pelicula="' + esc(pelicula.id) + '" tabindex="0">' +
      '<div class="poster" style="background:linear-gradient(145deg,' + esc(tema.c1) + ',' + esc(tema.c2) + ')">' +
      '<img class="poster-img" src="' + posterSvg(pelicula) + '" alt="Poster de ' + esc(pelicula.titulo) + '">' +
      numero +
      "</div>" +
      '<div class="pie-tarjeta">' +
      '<div class="pie-titulo" title="' + esc(pelicula.titulo) + '">' + esc(pelicula.titulo) + "</div>" +
      '<div class="pie-meta">' +
      '<span class="meta-rating">' + iconoSvg("estrella") + " " + esc(rating) + "</span>" +
      '<span class="meta-vistas">' + esc(pelicula.vistas) + " vistas</span>" +
      (pelicula.favorito ? '<span class="fav-badge">EN LISTA</span>' : "") +
      "</div>" +
      "</div>" +
      "</article>";
  }

  function enlazarTarjetas(contenedor) {
    if (!contenedor) return;
    function abrir(evento) {
      var nodo = evento.target.closest ? evento.target.closest("[data-pelicula]") : null;
      if (!nodo) return;
      ir("/pelicula/" + nodo.getAttribute("data-pelicula"));
    }
    contenedor.addEventListener("click", abrir);
    contenedor.addEventListener("keydown", function (evento) {
      if (evento.key === "Enter" || evento.key === " ") {
        evento.preventDefault();
        abrir(evento);
      }
    });
  }

  function enlazarCarrusel(idFila, idPrev, idNext) {
    var fila = $(idFila);
    var prev = $(idPrev);
    var next = $(idNext);
    if (!fila || !prev || !next) return;
    prev.addEventListener("click", function () {
      fila.scrollBy({ left: -560, behavior: "smooth" });
    });
    next.addEventListener("click", function () {
      fila.scrollBy({ left: 560, behavior: "smooth" });
    });
  }

  function actualizarNav(ruta) {
    var activa = ruta.indexOf("/pelicula/") === 0 ? "/inicio" : ruta;
    Array.prototype.forEach.call(document.querySelectorAll(".nav"), function (enlace) {
      enlace.classList.toggle("activo", enlace.getAttribute("href") === "#" + activa);
    });
    $("saludo").textContent = "Hola, " + (perfil ? perfil.nombre : "");
  }

  function renderizar() {
    var ruta = rutaActual();
    var publica = ruta === "/" || ruta === "/registro";
    $("cabecera").hidden = publica;
    if ($("pie")) $("pie").hidden = publica;

    if (!publica && !perfil) {
      location.hash = "#/registro";
      return;
    }

    if (!publica && perfil && !sesionValidada) {
      sesionValidada = true;
      get("/api/perfil", { id_usuario: perfil.id }).catch(function () {
        localStorage.removeItem(CLAVE);
        perfil = null;
        sesionValidada = false;
        toast("Tu sesion anterior ya no existe. Crea un nuevo perfil.", "error");
        ir("/registro");
      });
    }

    var vista = $("vista");
    vista.innerHTML = "";
    vista.className = publica ? "vista vista-publica" : "vista";
    window.scrollTo(0, 0);

    if (publica) {
      if (ruta === "/registro") renderRegistro(vista);
      else renderLanding(vista);
      return;
    }

    actualizarNav(ruta);
    if (ruta === "/inicio") renderInicio(vista);
    else if (ruta === "/explorar") renderExplorar(vista);
    else if (ruta === "/favoritos") renderFavoritos(vista);
    else if (ruta === "/historial") renderHistorial(vista);
    else if (ruta === "/perfil") renderPerfil(vista);
    else if (ruta.indexOf("/pelicula/") === 0) {
      var id = parseInt(ruta.split("/")[2], 10);
      if (isNaN(id)) renderNoEncontrado(vista);
      else renderFicha(vista, id);
    } else renderNoEncontrado(vista);
  }

  function renderNoEncontrado(vista) {
    vista.innerHTML =
      '<section class="estado-error">' +
      "<h2>Pagina no encontrada</h2>" +
      "<p>La ruta solicitada no existe dentro de StreamFlix.</p>" +
      '<button id="btn-404" class="boton-principal" type="button">Volver al inicio</button>' +
      "</section>";
    $("btn-404").addEventListener("click", function () { ir("/inicio"); });
  }

  function renderLanding(vista) {
    var continuar = perfil
      ? '<button id="landing-continuar" class="boton-secundario" type="button">Continuar como ' + esc(perfil.nombre) + "</button>"
      : "";

    var catalogoBase = [
      { id: 1, titulo: "Toy Story", genero: "ANIMACION", clasificacion: "G", anio: 1995 },
      { id: 2, titulo: "Big", genero: "COMEDIA_FAMILIAR", clasificacion: "PG", anio: 1988 },
      { id: 3, titulo: "Jumanji: Welcome to the Jungle", genero: "ACCION", clasificacion: "PG-13", anio: 2017 },
      { id: 4, titulo: "The Devil Wears Prada", genero: "DRAMA", clasificacion: "PG-13", anio: 2006 },
      { id: 5, titulo: "The Pacifier", genero: "COMEDIA_FAMILIAR", clasificacion: "PG", anio: 2005 },
      { id: 6, titulo: "Toy Story 2", genero: "ANIMACION", clasificacion: "G", anio: 1999 },
      { id: 7, titulo: "The Incredibles", genero: "ANIMACION", clasificacion: "PG", anio: 2004 },
      { id: 8, titulo: "San Andreas", genero: "ACCION", clasificacion: "PG-13", anio: 2015 },
      { id: 9, titulo: "The Conjuring", genero: "TERROR", clasificacion: "R", anio: 2013 },
      { id: 10, titulo: "Arrival", genero: "CIENCIA_FICCION", clasificacion: "PG-13", anio: 2016 },
      { id: 11, titulo: "The Revenant", genero: "DRAMA", clasificacion: "R", anio: 2015 },
      { id: 12, titulo: "The Goonies", genero: "AVENTURA", clasificacion: "PG", anio: 1985 },
      { id: 13, titulo: "Toy Story 3", genero: "ANIMACION", clasificacion: "G", anio: 2010 },
      { id: 14, titulo: "Toy Story 4", genero: "ANIMACION", clasificacion: "G", anio: 2019 },
      { id: 15, titulo: "Max Payne", genero: "ACCION", clasificacion: "R", anio: 2008 },
      { id: 16, titulo: "Fast & Furious", genero: "ACCION", clasificacion: "PG-13", anio: 2009 },
      { id: 17, titulo: "The Polar Express", genero: "ANIMACION", clasificacion: "G", anio: 2004 },
      { id: 18, titulo: "Cheaper by the Dozen", genero: "COMEDIA_FAMILIAR", clasificacion: "PG", anio: 2003 },
      { id: 19, titulo: "Black Adam", genero: "ACCION", clasificacion: "PG-13", anio: 2022 }
    ];

    function paredDiagonalHtml(lista) {
      var columnas = 6;
      var porColumna = 5;
      var html = "";
      for (var c = 0; c < columnas; c++) {
        var tarjetasCol = "";
        for (var r = 0; r < porColumna; r++) {
          var p = lista[(c * 3 + r) % lista.length];
          tarjetasCol += '<div class="fondo-poster"><img src="' + posterSvg(p) + '" alt=""></div>';
        }
        /* Duplicar contenido para bucle vertical infinito sin saltos */
        html += '<div class="fondo-col col-' + (c + 1) + '">' + tarjetasCol + tarjetasCol + "</div>";
      }
      return html;
    }

    vista.innerHTML =
      '<section class="landing">' +
      '<div id="landing-fondo-mosaico" class="landing-fondo-mosaico" aria-hidden="true">' +
      paredDiagonalHtml(catalogoBase) +
      "</div>" +
      '<div class="landing-capa">' +
      '<div class="landing-top">' +
      '<div class="marca landing-marca">STREAM<span>FLIX</span></div>' +
      "</div>" +
      '<div class="landing-contenido">' +
      '<span class="etiqueta">SENATI 2026  /  ARBOL MANUAL + WEKA J48</span>' +
      "<h1>Tu cine,<br>a tu medida.</h1>" +
      '<p class="landing-bajada">Explora un catalogo real de peliculas, registra tu perfil por edad y deja que el motor inteligente adapte las recomendaciones con cada calificacion.</p>' +
      '<div class="landing-acciones">' +
      '<button id="landing-crear" class="boton-principal" type="button">' + iconoSvg("play") + " Crear perfil ahora</button>" +
      continuar +
      "</div>" +
      '<div class="landing-chips">' +
      "<span>" + iconoSvg("estrella") + " Top 10 por vistas</span>" +
      "<span>" + iconoSvg("ia") + " Decision explicable J48</span>" +
      "<span>" + iconoSvg("check") + " Filtro estricto por edad</span>" +
      "</div>" +
      "</div></div></section>";

    $("landing-crear").addEventListener("click", function () { ir("/registro"); });
    if (perfil) {
      $("landing-continuar").addEventListener("click", function () { ir("/inicio"); });
    }

    get("/api/peliculas").then(function (peliculas) {
      if (Array.isArray(peliculas) && peliculas.length >= 6 && $("landing-fondo-mosaico")) {
        $("landing-fondo-mosaico").innerHTML = paredDiagonalHtml(peliculas);
      }
    }).catch(function () {});
  }

  function renderRegistro(vista) {
    var preview = [
      { id: 1, titulo: "Toy Story", genero: "ANIMACION", clasificacion: "G", anio: 1995 },
      { id: 16, titulo: "Fast & Furious", genero: "ACCION", clasificacion: "PG-13", anio: 2009 },
      { id: 12, titulo: "The Goonies", genero: "AVENTURA", clasificacion: "PG", anio: 1985 }
    ].map(function (p) {
      return '<img class="registro-mini-poster" src="' + posterSvg(p) + '" alt="' + esc(p.titulo) + '">';
    }).join("");

    vista.innerHTML =
      '<section class="registro">' +
      '<div class="registro-arte">' +
      '<a class="marca" href="#/">STREAM<span>FLIX</span></a>' +
      '<div class="registro-copy">' +
      "<h2>Un perfil.<br>Miles de historias.</h2>" +
      "<p>Solo pedimos tus datos basicos para adaptar el catalogo a tu edad y a tus gustos cinematograficos.</p>" +
      "<ul><li>Popular ahora segun vistas y promedio real</li><li>Recomendaciones personalizadas que evolucionan contigo</li><li>Sin contrase\u00f1a: acceso directo al motor IA</li></ul>" +
      "</div>" +
      '<div class="registro-tira">' + preview + "</div>" +
      "</div>" +
      '<div class="registro-formulario">' +
      '<form id="form-registro" class="tarjeta-formulario">' +
      '<span class="paso">PASO 1 DE 1</span>' +
      "<h2>Crea tu perfil</h2>" +
      '<p class="form-bajada">Entras directo al catalogo. No usamos contrase\u00f1a.</p>' +
      '<label for="nombre">Nombre del perfil</label>' +
      '<input id="nombre" name="nombre" type="text" maxlength="60" required placeholder="Ej. Camila">' +
      '<label for="edad">Edad</label>' +
      '<input id="edad" name="edad" type="number" min="0" max="120" required placeholder="Ej. 17">' +
      '<label for="pais">Pais</label>' +
      '<input id="pais" name="pais" type="text" required placeholder="Ej. Peru">' +
      '<div id="error-registro" class="error" hidden></div>' +
      '<button id="boton-registro" class="boton-principal" type="submit">Entrar a StreamFlix</button>' +
      '<a class="volver" href="#/">Volver al inicio</a>' +
      "</form></div></section>";

    $("form-registro").addEventListener("submit", function (evento) {
      evento.preventDefault();
      var error = $("error-registro");
      var boton = $("boton-registro");
      error.hidden = true;
      boton.disabled = true;
      boton.textContent = "Creando perfil...";
      post("/api/registrar", {
        nombre: $("nombre").value,
        edad: $("edad").value,
        pais: $("pais").value
      }).then(function (datos) {
        perfil = datos;
        sesionValidada = true;
        localStorage.setItem(CLAVE, JSON.stringify(datos));
        toast("Perfil creado. Bienvenido, " + datos.nombre + ".");
        ir("/inicio");
      }).catch(function (fallo) {
        error.textContent = fallo.message;
        error.hidden = false;
        boton.disabled = false;
        boton.textContent = "Entrar a StreamFlix";
      });
    });
  }

  function renderInicio(vista) {
    var promesa = Promise.all([
      get("/api/populares", { id_usuario: perfil.id, limite: 10, imagenes: "si" }),
      get("/api/recomendadas", { id_usuario: perfil.id, limite: 10 })
    ]);

    conSkeleton(vista, promesa, function (resultados) {
      var populares = resultados[0].peliculas;
      var recomendadas = resultados[1].peliculas;
      var destacada = recomendadas.length ? recomendadas[0] : (populares.length ? populares[0] : null);
      var temaHero = temaPelicula(destacada || { id: 1 });
      var top = populares.map(function (pelicula, indice) { return tarjetaHtml(pelicula, indice, true); }).join("");
      var paraTi = recomendadas.map(function (pelicula, indice) { return tarjetaHtml(pelicula, indice, false); }).join("");

      var generosAcceso = [
        { codigo: "ANIMACION", nombre: "Animacion", c1: "#1d6fb8", c2: "#0d1b4c" },
        { codigo: "ACCION", nombre: "Accion", c1: "#b91c1c", c2: "#18181b" },
        { codigo: "COMEDIA_FAMILIAR", nombre: "Comedia Familiar", c1: "#ea580c", c2: "#1e293b" },
        { codigo: "AVENTURA", nombre: "Aventura", c1: "#0f766e", c2: "#0a192f" },
        { codigo: "CIENCIA_FICCION", nombre: "Ciencia Ficcion", c1: "#155e75", c2: "#090d16" },
        { codigo: "DRAMA", nombre: "Drama", c1: "#9f1239", c2: "#18181b" },
        { codigo: "TERROR", nombre: "Terror", c1: "#312e81", c2: "#09090b" }
      ].map(function (g) {
        return '<a class="genero-card" href="#/explorar?genero=' + encodeURIComponent(g.codigo) +
          '" style="background:linear-gradient(135deg,' + g.c1 + ',' + g.c2 + ')">' +
          "<span>EXPLORAR</span><strong>" + esc(g.nombre) + "</strong></a>";
      }).join("");

      vista.innerHTML =
        '<section class="hero" style="background:radial-gradient(circle at 75% 32%, ' +
        esc(temaHero.c1) + '66, transparent 52%), linear-gradient(90deg, rgba(8,8,8,0.97) 0%, rgba(8,8,8,0.78) 54%, rgba(8,8,8,0.45) 100%), linear-gradient(135deg, ' +
        esc(temaHero.c1) + ', ' + esc(temaHero.c2) + ')">' +
        '<div class="hero-grid">' +
        '<div class="hero-contenido">' +
        '<span class="etiqueta">RECOMENDADO PRINCIPAL PARA TI</span>' +
        "<h1>" + esc(destacada ? destacada.titulo : "Sin titulos disponibles") + "</h1>" +
        (destacada
          ? '<div class="hero-metas">' +
            '<span class="clasif-pill">' + esc(formatoClasificacion(destacada.clasificacion)) + "</span>" +
            "<span>" + esc(formatoGenero(destacada.genero)) + "</span>" +
            "<span>" + esc(destacada.anio) + "</span>" +
            "<span>" + esc(destacada.duracion_min) + " min</span>" +
            '<span class="hero-rating">' + iconoSvg("estrella") + " " + esc(Number(destacada.promedio || 0).toFixed(2)) + "/5</span>" +
            "</div>"
          : "<p>Prueba ajustar tu perfil o explorar el catalogo.</p>") +
        '<div class="hero-botones">' +
        '<button id="hero-ver" class="boton-principal" type="button"' + (destacada ? "" : " disabled") + ">" + iconoSvg("play") + " Ver ficha y calificar</button>" +
        '<button id="hero-explorar" class="boton-secundario" type="button">Explorar catalogo</button>' +
        "</div></div>" +
        (destacada
          ? '<div class="hero-poster-wrap">' +
            '<div id="hero-poster-card" class="hero-poster-card" tabindex="0" role="button" aria-label="Abrir ficha de ' + esc(destacada.titulo) + '">' +
            '<img src="' + posterSvg(destacada) + '" alt="' + esc(destacada.titulo) + '">' +
            "</div></div>"
          : "") +
        "</div></section>" +
        '<section class="bloque">' +
        '<div class="fila-cabecera">' +
        '<div class="fila-titulos"><h3>Top 10 hoy</h3><span>Popular ahora: mas vistas y mejor promedio, aptas para tu edad</span></div>' +
        '<div class="carrusel-controles">' +
        '<button id="top-prev" class="boton-carrusel" type="button" aria-label="Anterior Top 10">' + iconoSvg("izq") + "</button>" +
        '<button id="top-next" class="boton-carrusel" type="button" aria-label="Siguiente Top 10">' + iconoSvg("der") + "</button>" +
        "</div></div>" +
        '<div id="top10" class="tarjetas">' + (top || '<p class="vacio">Sin titulos aptos.</p>') + "</div>" +
        "</section>" +
        '<section class="bloque">' +
        '<div class="fila-cabecera">' +
        '<div class="fila-titulos"><h3>Para ti</h3><span>' + esc(resultados[1].total) + " peliculas aptas y aun no vistas</span></div>" +
        '<div class="carrusel-controles">' +
        '<button id="parati-prev" class="boton-carrusel" type="button" aria-label="Anterior Para ti">' + iconoSvg("izq") + "</button>" +
        '<button id="parati-next" class="boton-carrusel" type="button" aria-label="Siguiente Para ti">' + iconoSvg("der") + "</button>" +
        "</div></div>" +
        '<div id="para-ti" class="tarjetas">' + (paraTi || '<p class="vacio">Aun no hay recomendaciones.</p>') + "</div>" +
        "</section>" +
        '<section class="bloque">' +
        '<div class="fila-cabecera"><div class="fila-titulos"><h3>Explorar por genero</h3><span>Acceso directo al catalogo filtrado</span></div></div>' +
        '<div class="generos-strip">' + generosAcceso + "</div>" +
        "</section>";

      if (destacada) {
        $("hero-ver").addEventListener("click", function () { ir("/pelicula/" + destacada.id); });
        var hCard = $("hero-poster-card");
        if (hCard) {
          hCard.addEventListener("click", function () { ir("/pelicula/" + destacada.id); });
          hCard.addEventListener("keydown", function (e) {
            if (e.key === "Enter" || e.key === " ") { e.preventDefault(); ir("/pelicula/" + destacada.id); }
          });
        }
      }
      $("hero-explorar").addEventListener("click", function () { ir("/explorar"); });
      enlazarTarjetas($("top10"));
      enlazarTarjetas($("para-ti"));
      enlazarCarrusel("top10", "top-prev", "top-next");
      enlazarCarrusel("para-ti", "parati-prev", "parati-next");
    });
  }

  function renderExplorar(vista) {
    var filtros = parametrosRuta();
    conSkeleton(vista, get("/api/catalogo", { id_usuario: perfil.id }), function (catalogo) {
      function unicos(valores) {
        var visto = {};
        var salida = [];
        valores.forEach(function (valor) {
          var clave = String(valor);
          if (!visto[clave]) {
            visto[clave] = true;
            salida.push(valor);
          }
        });
        return salida;
      }

      function opciones(valores, seleccionado, todos, formateador) {
        var salida = '<option value="">' + todos + "</option>";
        valores.forEach(function (valor) {
          var etiqueta = formateador ? formateador(valor) : valor;
          salida += '<option value="' + esc(valor) + '"' +
            (String(seleccionado) === String(valor) ? " selected" : "") + ">" +
            esc(etiqueta) + "</option>";
        });
        return salida;
      }

      var generos = unicos(catalogo.map(function (p) { return p.genero; })).sort();
      var clasificaciones = unicos(catalogo.map(function (p) { return p.clasificacion; })).sort();
      var anios = unicos(catalogo.map(function (p) { return Number(p.anio); }))
        .sort(function (a, b) { return b - a; });
      var busqueda = String(filtros.q || "").trim().toLowerCase();

      var aptas = catalogo.filter(function (pelicula) {
        if (!esApta(pelicula, perfil.edad)) return false;
        if (busqueda && String(pelicula.titulo).toLowerCase().indexOf(busqueda) < 0) return false;
        if (filtros.genero && pelicula.genero !== filtros.genero) return false;
        if (filtros.clasificacion && pelicula.clasificacion !== filtros.clasificacion) return false;
        if (filtros.anio && String(pelicula.anio) !== filtros.anio) return false;
        return true;
      });

      var tarjetas = aptas.map(function (pelicula, indice) {
        return tarjetaHtml(pelicula, indice, false);
      }).join("");

      var chipsRapidos = ['<a class="chip-filtro' + (!filtros.genero ? " activo" : "") + '" href="#/explorar">Todos</a>']
        .concat(generos.map(function (g) {
          return '<a class="chip-filtro' + (filtros.genero === g ? " activo" : "") +
            '" href="#/explorar?genero=' + encodeURIComponent(g) + '">' + esc(formatoGenero(g)) + "</a>";
        })).join("");

      var activos = [];
      if (filtros.q) activos.push('texto: "' + esc(filtros.q) + '"');
      if (filtros.genero) activos.push(esc(formatoGenero(filtros.genero)));
      if (filtros.clasificacion) activos.push(esc(formatoClasificacion(filtros.clasificacion)));
      if (filtros.anio) activos.push("a\u00f1o " + esc(filtros.anio));

      vista.innerHTML =
        '<section class="bloque">' +
        '<div class="fila-cabecera"><div class="fila-titulos"><h3>Explorar catalogo</h3><span>' + aptas.length +
        " titulos aptos para " + esc(perfil.edad) + " a\u00f1os</span></div></div>" +
        '<div class="chips-rapidos">' + chipsRapidos + "</div>" +
        '<form id="form-filtros" class="filtros">' +
        '<label for="f-q">Buscar titulo<input id="f-q" type="text" maxlength="60" placeholder="Ej. Toy Story" value="' +
        esc(filtros.q || "") + '"></label>' +
        '<label for="f-genero">Genero<select id="f-genero">' +
        opciones(generos, filtros.genero, "Todos los generos", formatoGenero) + "</select></label>" +
        '<label for="f-clasificacion">Clasificacion<select id="f-clasificacion">' +
        opciones(clasificaciones, filtros.clasificacion, "Todas", formatoClasificacion) + "</select></label>" +
        '<label for="f-anio">A\u00f1o<select id="f-anio">' +
        opciones(anios, filtros.anio, "Todos los a\u00f1os") + "</select></label>" +
        '<button class="boton-principal" type="submit">Aplicar</button>' +
        '<a class="boton-secundario" href="#/explorar">Limpiar</a>' +
        "</form>" +
        (activos.length ? '<div class="filtros-activos">' + activos.map(function (texto) {
          return "<span>" + texto + "</span>";
        }).join("") + "</div>" : "") +
        '<div id="catalogo" class="tarjetas-grid">' +
        (tarjetas || '<p class="vacio">No hay titulos con esos filtros. Prueba con otros valores.</p>') +
        "</div></section>";

      $("form-filtros").addEventListener("submit", function (evento) {
        evento.preventDefault();
        var consulta = [];
        var texto = $("f-q").value.trim();
        if (texto) consulta.push("q=" + encodeURIComponent(texto));
        if ($("f-genero").value) consulta.push("genero=" + encodeURIComponent($("f-genero").value));
        if ($("f-clasificacion").value) {
          consulta.push("clasificacion=" + encodeURIComponent($("f-clasificacion").value));
        }
        if ($("f-anio").value) consulta.push("anio=" + encodeURIComponent($("f-anio").value));
        ir("/explorar" + (consulta.length ? "?" + consulta.join("&") : ""));
      });
      enlazarTarjetas($("catalogo"));
    });
  }

  function renderFavoritos(vista) {
    conSkeleton(vista, get("/api/favoritos", { id_usuario: perfil.id }), function (datos) {
      var tarjetas = datos.peliculas.map(function (pelicula, indice) {
        return tarjetaHtml(pelicula, indice, false);
      }).join("");
      vista.innerHTML =
        '<section class="bloque">' +
        '<div class="fila-cabecera"><div class="fila-titulos"><h3>Mi lista</h3><span>' + datos.total +
        (datos.total === 1 ? " titulo guardado" : " titulos guardados") + "</span></div></div>" +
        '<div id="lista" class="tarjetas-grid">' +
        (tarjetas ||
          '<div class="vacio-caja"><p class="vacio">Aun no has guardado peliculas en tu lista.</p>' +
          '<a class="boton-principal" href="#/explorar">Explorar catalogo</a></div>') +
        "</div></section>";
      enlazarTarjetas($("lista"));
    });
  }

  function renderHistorial(vista) {
    conSkeleton(vista, get("/api/historial", { id_usuario: perfil.id }), function (datos) {
      var totalMinutos = 0;
      var sumaNotas = 0;
      datos.peliculas.forEach(function (p) {
        totalMinutos += Number(p.minutos_vistos || 0);
        sumaNotas += Number(p.nota || 0);
      });
      var promedioDado = datos.peliculas.length ? (sumaNotas / datos.peliculas.length).toFixed(1) : "0.0";

      var filas = datos.peliculas.map(function (pelicula) {
        return '<article class="historial-fila" data-pelicula="' + esc(pelicula.id) + '" tabindex="0">' +
          '<div class="historial-poster">' +
          '<img src="' + posterSvg(pelicula) + '" alt="' + esc(pelicula.titulo) + '">' +
          "</div>" +
          '<div class="historial-info"><strong>' + esc(pelicula.titulo) + "</strong>" +
          "<span>" + esc(formatoGenero(pelicula.genero)) + " &middot; " + esc(pelicula.anio) + " &middot; " +
          esc(formatoClasificacion(pelicula.clasificacion)) + "</span></div>" +
          '<div class="historial-nota"><strong>' + iconoSvg("estrella") + " " + esc(pelicula.nota) + "/5</strong><span>tu nota</span></div>" +
          '<div class="historial-fecha"><strong>' + esc(pelicula.fecha) + "</strong><span>" +
          esc(pelicula.minutos_vistos) + " min &middot; " + esc(pelicula.veces_vista) +
          (Number(pelicula.veces_vista) === 1 ? " vez" : " veces") + "</span></div>" +
          "</article>";
      }).join("");

      vista.innerHTML =
        '<section class="bloque historial">' +
        '<div class="fila-cabecera"><div class="fila-titulos"><h3>Historial de visualizacion</h3><span>' + datos.total +
        (datos.total === 1 ? " pelicula vista" : " peliculas vistas") + "</span></div></div>" +
        (datos.peliculas.length
          ? '<div class="historial-resumen">' +
            '<div><span>Peliculas vistas</span><strong>' + esc(datos.total) + "</strong></div>" +
            '<div><span>Tiempo acumulado</span><strong>' + esc(totalMinutos) + " min</strong></div>" +
            '<div><span>Nota promedio</span><strong>' + iconoSvg("estrella") + " " + esc(promedioDado) + "/5</strong></div>" +
            "</div>"
          : "") +
        (filas ||
          '<div class="vacio-caja"><p class="vacio">Aun no has marcado ninguna pelicula como vista.</p>' +
          '<a class="boton-principal" href="#/explorar">Descubrir peliculas</a></div>') +
        "</section>";
      enlazarTarjetas(vista.querySelector(".historial"));
    });
  }

  function renderPerfil(vista) {
    conSkeleton(vista, get("/api/perfil", { id_usuario: perfil.id }), function (datos) {
      var inicial = (datos.nombre || "U").charAt(0).toUpperCase();
      var filas = [
        ["Edad", datos.edad + " a\u00f1os"],
        ["Pais", datos.pais],
        ["Tipo de perfil", "Activo (sin contrase\u00f1a)"]
      ].map(function (par) {
        return '<div class="fila-dato"><span>' + esc(par[0]) + "</span><strong>" + esc(par[1]) + "</strong></div>";
      }).join("");

      vista.innerHTML =
        '<section class="perfil">' +
        "<h2>Mi perfil</h2>" +
        '<div class="perfil-tarjeta">' +
        '<div class="avatar">' + esc(inicial) + "</div>" +
        '<div class="perfil-identidad"><h3>' + esc(datos.nombre) + '</h3><p>Perfil activo en StreamFlix &middot; ID #' + esc(datos.id) + "</p></div>" +
        '<div class="perfil-datos">' + filas + "</div>" +
        "</div>" +
        '<div class="perfil-metricas">' +
        '<div class="metrica-card"><span>Genero Principal</span><strong>' + esc(formatoGenero(datos.genero_favorito)) + "</strong></div>" +
        '<div class="metrica-card"><span>Genero Secundario</span><strong>' + esc(formatoGenero(datos.genero_secundario)) + "</strong></div>" +
        '<div class="metrica-card"><span>Vistas Totales</span><strong>' + esc(datos.vistas) + " titulos</strong></div>" +
        "</div>" +
        '<div class="perfil-acciones">' +
        '<a class="boton-principal" href="#/inicio">Ir al inicio</a>' +
        '<a class="boton-secundario" href="#/historial">Ver historial</a>' +
        '<a class="boton-secundario" href="#/favoritos">Ver Mi lista</a>' +
        "</div>" +
        '<p class="nota">Al marcar "Ya la vi" en cualquier ficha, se guarda la interaccion en CSV, se recalculan tus preferencias y se actualiza tu perfil de recomendacion en tiempo real.</p>' +
        "</section>";
    });
  }

  function renderFicha(vista, id) {
    var promesa = Promise.all([
      get("/api/pelicula", { id_pelicula: id, id_usuario: perfil.id }),
      post("/api/recomendar", { id_usuario: perfil.id, id_pelicula: id }).catch(function () { return null; })
    ]);

    conSkeleton(vista, promesa, function (resultados) {
      var pelicula = resultados[0];
      var decision = resultados[1];
      var tema = temaPelicula(pelicula);
      var actores = String(pelicula.actores || "").split("|").filter(Boolean);
      var actoresHtml = actores.map(function (actor) {
        return '<span class="actor-chip">' + esc(actor) + "</span>";
      }).join("");

      var iaHtml = "";
      if (decision && Array.isArray(decision.pasos)) {
        var pasosHtml = decision.pasos.map(function (paso) {
          return "<li>" + esc(textoVisual(paso)) + "</li>";
        }).join("");
        iaHtml =
          '<div class="ficha-ia">' +
          '<div class="ficha-ia-cabecera">' +
          '<span class="ia-titulo">' + iconoSvg("ia") + " Analisis del Arbol de Decision</span>" +
          '<span class="ia-veredicto ' + (decision.recomendar ? "si" : "no") + '">' +
          (decision.recomendar ? "RECOMENDADA" : "NO RECOMENDADA") + "</span>" +
          "</div>" +
          '<ul class="ia-pasos">' + pasosHtml + "</ul>" +
          "</div>";
      }

      vista.innerHTML =
        '<section class="ficha">' +
        '<div class="ficha-fondo" style="background:radial-gradient(circle at 24% 25%, ' +
        esc(tema.c1) + '55, transparent 60%), radial-gradient(circle at 80% 70%, ' +
        esc(tema.c2) + '88, transparent 65%)"></div>' +
        '<div class="ficha-contenedor">' +
        '<button id="ficha-volver" class="boton-suave" type="button">' + iconoSvg("izq") + " Volver al catalogo</button>" +
        '<div class="ficha-cuerpo">' +
        '<div class="poster ficha-poster" style="background:linear-gradient(145deg,' + esc(tema.c1) + ',' + esc(tema.c2) + ')">' +
        '<img class="poster-img" src="' + posterSvg(pelicula) + '" alt="Poster de ' + esc(pelicula.titulo) + '">' +
        "</div>" +
        '<div class="ficha-info">' +
        '<span class="etiqueta">' + esc(tema.tag) + " &middot; FICHA DE PELICULA</span>" +
        "<h1>" + esc(pelicula.titulo) + " <small>(" + esc(pelicula.anio) + ")</small></h1>" +
        '<div class="ficha-metas">' +
        '<span class="clasif-pill">' + esc(formatoClasificacion(pelicula.clasificacion)) + "</span>" +
        "<span>" + esc(formatoGenero(pelicula.genero)) + "</span>" +
        "<span>" + esc(pelicula.duracion_min) + " min</span>" +
        "<span>" + esc(textoVisual(pelicula.idioma_original)) + "</span>" +
        "<span>" + esc(textoVisual(pelicula.pais_origen)) + "</span>" +
        "</div>" +
        '<div class="ficha-detalles">' +
        '<div><strong>Estudio:</strong> <span>' + esc(pelicula.casa_productora) + "</span></div>" +
        '<div><strong>Reparto principal:</strong> <div class="actores-lista">' + actoresHtml + "</div></div>" +
        "</div>" +
        '<div class="ficha-stats">' +
        '<div><strong>' + iconoSvg("ojo") + " " + esc(pelicula.vistas) + "</strong><span>vistas globales</span></div>" +
        '<div><strong>' + iconoSvg("estrella") + " " + esc(Number(pelicula.promedio || 0).toFixed(2)) + "</strong><span>promedio / 5</span></div>" +
        "</div>" +
        '<div class="ficha-acciones">' +
        '<button id="boton-favorito" class="boton-suave' + (pelicula.favorito ? " favorito" : "") +
        '" type="button">' + (pelicula.favorito ? iconoSvg("check") + " En Mi lista (Quitar)" : iconoSvg("lista") + " Guardar en Mi lista") + "</button>" +
        "</div>" +
        '<form id="form-vista" class="calificar">' +
        '<label for="nota">Tu calificacion</label>' +
        '<div id="estrellas-selector" class="estrellas-selector" role="group" aria-label="Seleccionar calificacion de 1 a 5">' +
        '<button type="button" class="estrella-btn" data-nota="1" title="1 - No me gusto">' + iconoSvg("estrella") + "</button>" +
        '<button type="button" class="estrella-btn" data-nota="2" title="2 - Regular">' + iconoSvg("estrella") + "</button>" +
        '<button type="button" class="estrella-btn" data-nota="3" title="3 - Bien">' + iconoSvg("estrella") + "</button>" +
        '<button type="button" class="estrella-btn" data-nota="4" title="4 - Muy buena">' + iconoSvg("estrella") + "</button>" +
        '<button type="button" class="estrella-btn" data-nota="5" title="5 - Me encanto">' + iconoSvg("estrella") + "</button>" +
        "</div>" +
        '<select id="nota" name="nota">' +
        '<option value="5">5 - Me encanto</option><option value="4">4 - Muy buena</option>' +
        '<option value="3">3 - Bien</option><option value="2">2 - Regular</option>' +
        '<option value="1">1 - No me gusto</option>' +
        "</select>" +
        '<button id="boton-vista" class="boton-principal" type="submit">' + iconoSvg("check") + " Ya la vi</button>" +
        "</form>" +
        iaHtml +
        "</div></div></div></section>";

      function pintarEstrellas(valor) {
        var n = Number(valor);
        Array.prototype.forEach.call(document.querySelectorAll(".estrella-btn"), function (b) {
          b.classList.toggle("activa", Number(b.getAttribute("data-nota")) <= n);
        });
      }
      pintarEstrellas($("nota").value);
      $("nota").addEventListener("change", function () { pintarEstrellas(this.value); });
      Array.prototype.forEach.call(document.querySelectorAll(".estrella-btn"), function (b) {
        b.addEventListener("click", function () {
          var v = this.getAttribute("data-nota");
          $("nota").value = v;
          pintarEstrellas(v);
        });
      });

      $("ficha-volver").addEventListener("click", function () { ir("/inicio"); });
      $("boton-favorito").addEventListener("click", function () {
        var boton = this;
        boton.disabled = true;
        boton.textContent = "Guardando...";
        post("/api/favorito", {
          id_usuario: perfil.id,
          id_pelicula: pelicula.id,
          guardar: pelicula.favorito ? "no" : "si"
        }).then(function (resultado) {
          toast((resultado.guardado ? "Guardada en Mi lista: " : "Quitada de Mi lista: ") +
            resultado.titulo + ". Total: " + resultado.total + ".");
          renderFicha(vista, pelicula.id);
        }).catch(function (fallo) {
          toast(fallo.message, "error");
          boton.disabled = false;
          boton.textContent = pelicula.favorito ? "En Mi lista (Quitar)" : "Guardar en Mi lista";
        });
      });
      $("form-vista").addEventListener("submit", function (evento) {
        evento.preventDefault();
        var boton = $("boton-vista");
        boton.disabled = true;
        boton.textContent = "Guardando...";
        post("/api/ver", {
          id_usuario: perfil.id,
          id_pelicula: pelicula.id,
          nota: $("nota").value
        }).then(function (resultado) {
          toast("Guardado: " + resultado.titulo + " con nota " + resultado.nota + ". Recomendaciones actualizadas.");
          renderFicha(vista, pelicula.id);
        }).catch(function (fallo) {
          toast(fallo.message, "error");
          boton.disabled = false;
          boton.textContent = "Ya la vi";
        });
      });
    });
  }

  $("cambiar").addEventListener("click", function () {
    localStorage.removeItem(CLAVE);
    perfil = null;
    sesionValidada = false;
    toast("Perfil cerrado.");
    ir("/");
  });

  window.addEventListener("hashchange", renderizar);
  renderizar();
}());
