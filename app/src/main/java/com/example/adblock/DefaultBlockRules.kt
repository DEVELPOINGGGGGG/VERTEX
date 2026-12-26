package com.example.adblock

/**
 * Built-in high-signal ad, tracker, popup, and YouTube ad-free rules plus universal
 * document-start JS/CSS shields injected into ALL websites.
 */
object DefaultBlockRules {

    val AD_DOMAINS: Set<String> = setOf(
        // Google / DoubleClick Ads
        "doubleclick.net",
        "adservice.google.com",
        "adservice.google.co.in",
        "pagead2.googlesyndication.com",
        "pagead2.googleadservices.com",
        "googleadservices.com",
        "googlesyndication.com",
        "tpc.googlesyndication.com",
        "ads.google.com",
        "fundingchoicesmessages.google.com",
        "imasdk.googleapis.com",
        "ade.googlesyndication.com",
        "static.doubleclick.net",
        "ad.doubleclick.net",
        "ads.youtube.com",
        "ad.youtube.com",
        "s0.2mdn.net",
        "s1.2mdn.net",
        "2mdn.net",
        "securepubads.g.doubleclick.net",
        "pubads.g.doubleclick.net",
        "cm.g.doubleclick.net",
        "stats.g.doubleclick.net",
        "partner.googleadservices.com",
        "www.googletagservices.com",
        "googletagservices.com",
        "adclick.g.doubleclick.net",
        "googleads.g.doubleclick.net",
        "googleads4.g.doubleclick.net",
        "mediapartners.google.com",
        // Major Ad Networks & SSPs
        "adnxs.com",
        "ib.adnxs.com",
        "secure.adnxs.com",
        "rubiconproject.com",
        "fastlane.rubiconproject.com",
        "pubmatic.com",
        "ads.pubmatic.com",
        "openx.net",
        "rtb.openx.net",
        "criteo.com",
        "criteo.net",
        "static.criteo.net",
        "gum.criteo.com",
        "dis.criteo.com",
        "taboola.com",
        "cdn.taboola.com",
        "trc.taboola.com",
        "outbrain.com",
        "widgets.outbrain.com",
        "log.outbrain.com",
        "amplify.outbrain.com",
        "amazon-adsystem.com",
        "aax.amazon-adsystem.com",
        "c.amazon-adsystem.com",
        "s.amazon-adsystem.com",
        "media.net",
        "contextual.media.net",
        "adform.net",
        "track.adform.net",
        "advertising.com",
        "ads.yahoo.com",
        "analytics.yahoo.com",
        "gemini.yahoo.com",
        "ads.twitter.com",
        "static.ads-twitter.com",
        "ads-api.twitter.com",
        "ads.linkedin.com",
        "ads.tiktok.com",
        "business-api.tiktok.com",
        "ads.pinterest.com",
        "ads.reddit.com",
        "alb.reddit.com",
        "events.redditmedia.com",
        "unityads.unity3d.com",
        "applovin.com",
        "d.applovin.com",
        "vungle.com",
        "ironsrc.com",
        "chartboost.com",
        "inmobi.com",
        "mopub.com",
        "smaato.net",
        "adcolony.com",
        // Popunder / Redirect / Aggressive Ad Networks
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "onclickads.net",
        "onclickalgo.com",
        "onclicksuper.com",
        "exoclick.com",
        "syndication.exoclick.com",
        "realsrv.com",
        "a.realsrv.com",
        "juicyads.com",
        "trafficjunky.net",
        "trafficjunky.com",
        "traffichaus.com",
        "trafficfactory.biz",
        "revcontent.com",
        "trends.revcontent.com",
        "mgid.com",
        "jsc.mgid.com",
        "zergnet.com",
        "bidswitch.net",
        "casalemedia.com",
        "sharethrough.com",
        "indexww.com",
        "spotxchange.com",
        "smartadserver.com",
        "quantserve.com",
        "scorecardresearch.com",
        "bluekai.com",
        "krxd.net",
        "mathtag.com",
        "rlcdn.com",
        "moatads.com",
        "z.moatads.com",
        "adsafeprotected.com",
        "doubleverify.com",
        "teads.tv",
        "triplelift.com",
        "33across.com",
        "sovrn.com",
        "lijit.com",
        "yieldmo.com",
        "mediamath.com",
        "turn.com",
        "serving-sys.com",
        "adroll.com",
        "d.adroll.com",
        "clicktale.net",
        "admob.com",
        "app-measurement.com",
        "adtago.s3.amazonaws.com",
        "ads.spotify.com",
        "audio-ak-spotify-com.akamaized.net",
        "spclient.wg.spotify.com",
        "bidvertiser.com",
        "adsterra.com",
        "highperformanceformat.com",
        "highcpmgate.com",
        "profitabledisplaynetwork.com",
        "profitablegatecpm.com",
        "effectiveratecpm.com",
        "topcreativeformat.com",
        "hilltopads.net",
        "admaven.com",
        "clickadu.com",
        "monetag.com",
        "push.house",
        "richads.com",
        "epom.com",
        "buysellads.com",
        "carbonads.com",
        "ethicalads.io",
        "fls-na.amazon.com",
        "assoc-amazon.com",
        "zedo.com",
        "infolinks.com",
        "chitika.net",
        "adblade.com",
        "adyoulike.com",
        "nativo.com",
        "kargo.com",
        "connatix.com",
        "primis.tech",
        "playwire.com",
        "nitropay.com",
        "ezoic.net",
        "ezojs.com",
        "mediavine.com",
        "raptive.com",
        "adthrive.com",
        "freestar.com",
        "pub.network",
        "aniview.com",
        "springserve.com",
        "stickyadstv.com",
        "zemanta.com",
        "adcolony.com",
        "vlitag.com",
        "mgid.com",
        "adskeeper.com",
        "adskeeper.co.uk",
        "tsyndicate.com",
        "magsrv.com",
        "pemsrv.com",
        "a-ads.com",
        "coinzilla.com",
        "bitmedia.io",
        "yllix.com",
        "plugrush.com",
        "galaksion.com",
        "evadav.com",
        "adcash.com",
        "acscdn.com",
        "pushame.com",
        "alwingulla.com",
        "nap5k.com",
        "itweep.com",
        "whos.amung.us",
        "histats.com",
        "statcounter.com",
        "adtrue.com",
        "content-ad.net",
        "contentad.net",
        "bidtellect.com",
        "diDNA.io".lowercase(),
        "setupad.com",
        "snigelweb.com",
        "venatusmedia.com",
        "playtech.com"
    )

    val TRACKER_DOMAINS: Set<String> = setOf(
        "google-analytics.com",
        "www.google-analytics.com",
        "ssl.google-analytics.com",
        "googletagmanager.com",
        "www.googletagmanager.com",
        "analytics.google.com",
        "connect.facebook.net",
        "pixel.facebook.com",
        "tr.facebook.com",
        "an.facebook.com",
        "analytics.tiktok.com",
        "tr.snapchat.com",
        "sc-static.net",
        "bat.bing.com",
        "clarity.ms",
        "www.clarity.ms",
        "hotjar.com",
        "static.hotjar.com",
        "script.hotjar.com",
        "mixpanel.com",
        "api.mixpanel.com",
        "cdn.mxpnl.com",
        "segment.io",
        "api.segment.io",
        "cdn.segment.com",
        "amplitude.com",
        "api.amplitude.com",
        "api2.amplitude.com",
        "fullstory.com",
        "rs.fullstory.com",
        "mouseflow.com",
        "crazyegg.com",
        "newrelic.com",
        "js-agent.newrelic.com",
        "bam.nr-data.net",
        "bugsnag.com",
        "sentry.io",
        "heapanalytics.com",
        "branch.io",
        "app.link",
        "appsflyer.com",
        "adjust.com",
        "kochava.com",
        "onesignal.com",
        "omtrdc.net",
        "demdex.net",
        "everesttech.net",
        "imrworldwide.com",
        "chartbeat.com",
        "chartbeat.net",
        "parsely.com",
        "pixel.quantserve.com",
        "sb.scorecardresearch.com",
        "b.scorecardresearch.com",
        "tags.tiqcdn.com",
        "ct.pinterest.com",
        "px.ads.linkedin.com",
        "snap.licdn.com",
        "analytics.twitter.com",
        "t.co",
        "browser-intake-datadoghq.com",
        "stats.wp.com",
        "pixel.wp.com",
        "coinhive.com",
        "coin-hive.com",
        "cryptoloot.pro",
        "minero.cc",
        "luckyorange.com",
        "inspectlet.com",
        "smartlook.com",
        "logrocket.com",
        "contentsquare.net",
        "heap.io",
        "braze.com",
        "moengage.com",
        "clevertap.com",
        "tealiumiq.com",
        "yieldlab.net",
        "id5-sync.com",
        "crwdcntrl.net",
        "adobedtm.com"
    )

    val YOUTUBE_AD_PATH_PATTERNS: List<String> = listOf(
        "/api/stats/ads",
        "/api/stats/atr",
        "/pagead/",
        "/pagead/paralleladview",
        "/pagead/viewthroughconversion",
        "/ptracking?",
        "/get_midroll_info",
        "/youtubei/v1/player/ad_break",
        "/youtubei/v1/ad_break",
        "/generate_204?ad",
        "/pcs/activeview",
        "/pagead/interaction",
        "/pagead/adview",
        "/pagead/conversion",
        "imasdk.googleapis.com",
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "&adformat=",
        "&ad_type=",
        "&oad=",
        "aclk?",
        "adunit=",
        "ctier=L",
        "/ad_data_204",
        "/error_204?t=jserror&level=WARNING"
    )

    val GENERIC_AD_URL_PATTERNS: List<String> = listOf(
        "/adserver/",
        "/adserver.",
        "/ads/banner",
        "/ads/pop",
        "/ads/js/",
        "/ads/v1/",
        "/ads/v2/",
        "/ads.js",
        "/ad.js",
        "/ads.min.js",
        "/adsense/",
        "/adsbygoogle.js",
        "/pagead/",
        "/popunder",
        "/pop_under",
        "/popup_ad",
        "/ad_iframe",
        "/adunit/",
        "/ad-unit/",
        "/prebid.js",
        "/prebid-",
        "/gpt.js",
        "/pubads",
        "/adsystem/",
        "/advert.js",
        "/advert/",
        "/adverts/",
        "/sponsored_content",
        "/native-ad",
        "/banner_ad",
        "/interstitial",
        "/fbevents.js",
        "/analytics.js",
        "/gtm.js",
        "/collect?v=2&tid=",
        "/telemetry/",
        "/track.js",
        "/tracker.js",
        "/pixel.gif",
        "/outbrain.js",
        "/taboola.js",
        "/mgid.js",
        "/revcontent.js",
        "/exoclick",
        "/propeller",
        "/adsterra"
    )

    /**
     * Suspicious third-party ad/tracker subdomain prefixes checked across ALL websites.
     */
    val AD_SUBDOMAIN_PREFIXES: List<String> = listOf(
        "ads.",
        "ad.",
        "adserver.",
        "adservice.",
        "adsystem.",
        "adv.",
        "advert.",
        "banners.",
        "banner.",
        "pop.",
        "popup.",
        "popunder.",
        "tracker.",
        "track.",
        "tracking.",
        "telemetry.",
        "metrics.",
        "pixel.",
        "analytics."
    )

    /**
     * Universal document-start JS shield injected into ALL websites.
     * - Blocks popup/popunder hijacks (`window.open`) on every site
     * - Intercepts `fetch` & `XMLHttpRequest` for ad/tracker endpoints across every site
     * - Injects universal cosmetic CSS hiding banners, iframes, sponsored feeds & sticky ads
     * - Runs a lightweight MutationObserver to remove dynamically inserted ads & popups
     * - Adds extra YouTube ad-free pruning, auto-skip, background playback & MP4 button
     */
    fun buildShieldScript(
        allWebsitesAdBlock: Boolean,
        youtubeAdBlock: Boolean,
        cosmeticFiltering: Boolean,
        backgroundPlay: Boolean,
        isYoutubeHost: Boolean
    ): String = """
        (function() {
          if (window.__vortexShieldInstalled) {
            if (window.__vortexUpdateUi) window.__vortexUpdateUi();
            return;
          }
          window.__vortexShieldInstalled = true;

          const ALL_ADS = $allWebsitesAdBlock;
          const BG_PLAY = $backgroundPlay;
          const YT_SHIELD = $youtubeAdBlock;
          const COSMETIC = $cosmeticFiltering;
          const IS_YT = $isYoutubeHost || /(^|\.)youtube\.com$|youtu\.be$/i.test(location.hostname);

          function injectCss(id, css) {
            if (document.getElementById(id)) return;
            const target = document.head || document.documentElement;
            if (!target) return;
            const style = document.createElement('style');
            style.id = id;
            style.textContent = css;
            target.appendChild(style);
          }

          // 1. Keep media playing when app is backgrounded or screen locks
          if (BG_PLAY) {
            try {
              Object.defineProperty(document, 'hidden', { get: () => false, configurable: true });
              Object.defineProperty(document, 'visibilityState', { get: () => 'visible', configurable: true });
              Object.defineProperty(document, 'webkitHidden', { get: () => false, configurable: true });
              Object.defineProperty(document, 'webkitVisibilityState', { get: () => 'visible', configurable: true });
              const origAddEventListener = EventTarget.prototype.addEventListener;
              EventTarget.prototype.addEventListener = function(type, listener, options) {
                if (type === 'visibilitychange' || type === 'webkitvisibilitychange' || type === 'pagehide') {
                  return;
                }
                return origAddEventListener.call(this, type, listener, options);
              };
              window.addEventListener('visibilitychange', e => e.stopImmediatePropagation(), true);
              document.addEventListener('visibilitychange', e => e.stopImmediatePropagation(), true);
              document.hasFocus = () => true;
            } catch (e) {}
          }

          // 2. Universal Ad & Popup Blocker for ALL Websites
          const AD_URL_RE = /(doubleclick\.net|googlesyndication\.com|googleadservices\.com|adservice\.google|taboola\.com|outbrain\.com|mgid\.com|revcontent\.com|criteo\.(com|net)|popads\.net|popcash\.net|propellerads|exoclick|adsterra|hilltopads|admaven|monetag|clickadu|amazon-adsystem|adnxs\.com|pubmatic\.com|rubiconproject|openx\.net|adform\.net|scorecardresearch|quantserve|moatads|hotjar|clarity\.ms|fbevents\.js|analytics\.js|adsbygoogle|prebid\.js|gpt\.js|\/adserver|\/pagead\/|\/ptracking|\/get_midroll_info|\/api\/stats\/ads|\/player\/ad_break|\/popunder|\/interstitial)/i;

          if (ALL_ADS) {
            // Stop popups & popunders opened by ad scripts
            const origOpen = window.open;
            window.open = function(url, target, features) {
              const s = String(url || '');
              if (!s || AD_URL_RE.test(s) || /^about:blank/i.test(s) || /^javascript:/i.test(s)) {
                if (window.VortexBridge) window.VortexBridge.onJsAdBlocked('popup:' + s.slice(0, 60));
                return null;
              }
              try {
                const parsed = new URL(s, location.href);
                if (parsed.hostname !== location.hostname && /ad|pop|click|track|promo|redirect|offer|bet|casino/i.test(parsed.hostname)) {
                  if (window.VortexBridge) window.VortexBridge.onJsAdBlocked('cross-popup:' + parsed.hostname);
                  return null;
                }
              } catch (e) {}
              return origOpen ? origOpen.call(this, url, target, features) : null;
            };

            // Intercept XHR for ad/tracker requests on ALL websites
            const origXhrOpen = XMLHttpRequest.prototype.open;
            XMLHttpRequest.prototype.open = function(method, url) {
              const reqUrl = String(url || '');
              if (AD_URL_RE.test(reqUrl)) {
                this.__vortexBlocked = true;
                if (window.VortexBridge) window.VortexBridge.onJsAdBlocked('xhr:' + reqUrl.slice(0, 60));
                return origXhrOpen.call(this, method, 'data:text/plain;charset=utf-8,');
              }
              return origXhrOpen.apply(this, arguments);
            };

            // Intercept sendBeacon for ad & tracking telemetry across ALL websites
            if (navigator.sendBeacon) {
              const origBeacon = navigator.sendBeacon.bind(navigator);
              navigator.sendBeacon = function(url, data) {
                const s = String(url || '');
                if (AD_URL_RE.test(s) || /\/api\/stats\/ads|\/pagead\/|\/ptracking/i.test(s)) {
                  if (window.VortexBridge) window.VortexBridge.onJsAdBlocked('beacon');
                  return true;
                }
                return origBeacon(url, data);
              };
            }
          }

          // 3. Universal Cosmetic Filtering CSS for ALL Websites
          if (COSMETIC && ALL_ADS && !IS_YT) {
            const universalCss = `
              ins.adsbygoogle,
              iframe[src*="doubleclick.net"],
              iframe[src*="googlesyndication.com"],
              iframe[src*="googleadservices.com"],
              iframe[src*="adnxs.com"],
              iframe[src*="criteo."],
              iframe[src*="taboola.com"],
              iframe[src*="outbrain.com"],
              iframe[src*="mgid.com"],
              iframe[src*="exoclick."],
              iframe[src*="adsterra."],
              iframe[src*="propellerads."],
              iframe[src*="popads."],
              iframe[id^="google_ads_iframe"],
              div[id^="google_ads_"],
              div[id^="div-gpt-ad"],
              div[id*="taboola"],
              div[class*="taboola"],
              div[id*="outbrain"],
              div[class*="outbrain"],
              .adsbygoogle,
              .ad-banner,
              .ad-box,
              .ad-card,
              .ad-container,
              .ad-frame,
              .ad-header,
              .ad-leaderboard,
              .ad-overlay,
              .ad-placement,
              .ad-placeholder,
              .ad-rail,
              .ad-section,
              .ad-sidebar,
              .ad-slot,
              .ad-sticky,
              .ad-unit,
              .ad-wrapper,
              .ads-box,
              .ads-container,
              .ads-wrapper,
              .advert,
              .advertisement,
              .advertising,
              .banner-ad,
              .dfp-ad,
              .ezoic-ad,
              .floating-ad,
              .google-ad,
              .mgid-widget,
              .native-ad,
              .outbrain-widget,
              .promoted-content,
              .revcontent-widget,
              .sponsored-ad,
              .sponsored-card,
              .sponsored-content,
              .sponsored-post,
              .sticky-ad,
              .sticky-footer-ad,
              .top-ad,
              [data-ad],
              [data-ad-slot],
              [data-ad-unit],
              [data-ad-region],
              [data-adsbygoogle-status],
              [data-google-query-id],
              [data-revive-zoneid],
              [aria-label="Advertisement"],
              [aria-label="Sponsored"] {
                display: none !important;
                visibility: hidden !important;
                height: 0 !important;
                min-height: 0 !important;
                max-height: 0 !important;
                margin: 0 !important;
                padding: 0 !important;
                overflow: hidden !important;
                pointer-events: none !important;
              }
            `;
            injectCss('vortex-universal-cosmetic', universalCss);
            document.addEventListener('DOMContentLoaded', () => injectCss('vortex-universal-cosmetic', universalCss));

            // Observe and strip dynamically inserted ad iframes/nodes across ALL websites
            let sweepScheduled = false;
            function sweepAdNodes() {
              sweepScheduled = false;
              const frames = document.querySelectorAll('iframe[src]');
              for (let i = 0; i < frames.length; i++) {
                const src = frames[i].getAttribute('src') || '';
                if (AD_URL_RE.test(src)) {
                  frames[i].remove();
                  if (window.VortexBridge) window.VortexBridge.onJsAdBlocked('iframe');
                }
              }
              const slots = document.querySelectorAll('ins.adsbygoogle, [id^="div-gpt-ad"], [data-ad-slot]');
              for (let i = 0; i < slots.length; i++) {
                slots[i].style.setProperty('display', 'none', 'important');
              }
            }
            const startObserver = () => {
              if (!document.documentElement) return;
              const obs = new MutationObserver(() => {
                if (!sweepScheduled) {
                  sweepScheduled = true;
                  setTimeout(sweepAdNodes, 350);
                }
              });
              obs.observe(document.documentElement, { childList: true, subtree: true });
              sweepAdNodes();
            };
            if (document.documentElement) startObserver();
            else document.addEventListener('DOMContentLoaded', startObserver);
          }

          // 4. Universal fetch interceptor (ALL sites + YouTube JSON pruning)
          const origFetch = window.fetch;
          if (origFetch) {
            window.fetch = async function(...args) {
              const reqUrl = typeof args[0] === 'string' ? args[0] : (args[0] && args[0].url) || '';
              if ((ALL_ADS || (IS_YT && YT_SHIELD)) && AD_URL_RE.test(reqUrl)) {
                if (window.VortexBridge) window.VortexBridge.onJsAdBlocked('fetch:' + reqUrl.slice(0, 60));
                return new Response('{}', { status: 200, headers: { 'Content-Type': 'application/json' } });
              }
              const response = await origFetch.apply(this, args);
              if (IS_YT && YT_SHIELD && (
                  reqUrl.includes('/youtubei/v1/player') ||
                  reqUrl.includes('/youtubei/v1/next')
              )) {
                try {
                  const cloned = response.clone();
                  const data = await cloned.json();
                  pruneAds(data);
                  const newHeaders = new Headers(response.headers);
                  newHeaders.delete('content-encoding');
                  newHeaders.delete('content-length');
                  return new Response(JSON.stringify(data), {
                    status: response.status,
                    statusText: response.statusText,
                    headers: newHeaders
                  });
                } catch (e) {}
              }
              return response;
            };
          }

          // 5. YouTube Ad-Free Engine (player ads only — never mutate search/browse/title data)
          const AD_KEYS = [
            'adPlacements', 'playerAds', 'adSlots', 'adBreakHeartbeatParams', 'adBreakParams',
            'adBreakRenderer'
          ];
          function pruneAds(obj) {
            if (!obj || typeof obj !== 'object') return obj;
            for (const k of AD_KEYS) {
              if (k in obj) {
                if (Array.isArray(obj[k])) obj[k] = [];
                else delete obj[k];
              }
            }
            if (obj.playerResponse && typeof obj.playerResponse === 'object') {
              pruneAds(obj.playerResponse);
            }
            if (obj.onResponseReceivedEndpoints && Array.isArray(obj.onResponseReceivedEndpoints)) {
              obj.onResponseReceivedEndpoints = obj.onResponseReceivedEndpoints.filter(ep => {
                try {
                  const s = JSON.stringify(ep || '');
                  return !s.includes('enforcementMessageViewModel');
                } catch (e) { return true; }
              });
            }
            return obj;
          }

          if (IS_YT) {
            try {
              let _ytInitPlayer = window.ytInitialPlayerResponse;
              Object.defineProperty(window, 'ytInitialPlayerResponse', {
                get: () => _ytInitPlayer,
                set: (v) => { _ytInitPlayer = YT_SHIELD ? pruneAds(v) : v; },
                configurable: true
              });
            } catch (e) {}

            const ytAdCss = YT_SHIELD ? (
              'ytm-promoted-sparkles-web-renderer,' +
              'ytm-promoted-sparkles-text-search-renderer,' +
              'ytm-promoted-video-renderer,' +
              'ytm-promoted-item-renderer,' +
              'ytm-sparkles-light-cta-button-renderer,' +
              'ytm-ad-slot-renderer,' +
              'ad-slot-renderer,' +
              'player-ads,' +
              'feed-ad-metadata-view-model,' +
              'ytm-ad-break-service-renderer,' +
              'ytm-in-feed-ad-layout-renderer,' +
              'ytm-companion-ad-renderer,' +
              'ytm-banner-promo-renderer,' +
              'ytm-statement-banner-renderer,' +
              'ytm-search-pyv-renderer,' +
              'ytm-display-ad-renderer,' +
              'ytm-brand-video-shelf-renderer,' +
              'ytm-app-promo-renderer,' +
              'ytm-upsell-dialog-renderer,' +
              'ytm-mealbar-promo-renderer,' +
              'ytm-enforcement-message-view-model,' +
              'ytm-rich-item-renderer:has(ytm-ad-slot-renderer),' +
              'ytm-reel-video-renderer:has(ytm-ad-slot-renderer),' +
              'ytd-ad-slot-renderer,' +
              'ytd-in-feed-ad-layout-renderer,' +
              'ytd-promoted-sparkles-web-renderer,' +
              'ytd-display-ad-renderer,' +
              'ytd-banner-promo-renderer,' +
              'ytd-statement-banner-renderer,' +
              'ytd-player-legacy-desktop-watch-ads-renderer,' +
              'tp-yt-paper-dialog:has(ytd-enforcement-message-view-model),' +
              '#masthead-ad,' +
              '.ytp-ad-module,' +
              '.ytp-ad-overlay-container,' +
              '.ytp-ad-player-overlay-layout,' +
              '.ytp-ad-preview-container,' +
              '.ytp-ad-skip-button-slot,' +
              '.ytp-ad-message-container,' +
              '.ytp-ad-image-overlay,' +
              '.video-ads,' +
              '.ad-container,' +
              '.ad-div,' +
              '[layout="display-ad"],' +
              '[target-id="engagement-panel-ads"] {' +
              ' display: none !important; visibility: hidden !important; height: 0 !important;' +
              ' min-height: 0 !important; max-height: 0 !important; opacity: 0 !important; pointer-events: none !important; }'
            ) : '';

            const ytCss = ytAdCss + `

              /* Keep YouTube search autocomplete suggestions above feed without altering native card layout */
              .sbdd_a,
              .sbsb_a,
              .searchbox-dropdown,
              ytm-searchbox-suggestions,
              .ytSearchboxComponentSuggestionsContainer {
                z-index: 2147483630 !important;
              }

              #vortex-yt-dl-btn {
                position: fixed;
                right: 12px;
                bottom: 74px;
                z-index: 2147483620;
                display: flex;
                align-items: center;
                gap: 6px;
                padding: 9px 13px;
                border-radius: 999px;
                border: 1px solid rgba(255, 138, 80, 0.55);
                background: linear-gradient(135deg, rgba(255, 87, 34, 0.94), rgba(230, 74, 25, 0.94));
                color: #FFFFFF;
                font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                font-size: 13px;
                font-weight: 700;
                letter-spacing: 0.2px;
                box-shadow: 0 8px 24px rgba(0, 0, 0, 0.45), 0 0 18px rgba(255, 87, 34, 0.35);
                cursor: pointer;
                user-select: none;
                -webkit-tap-highlight-color: transparent;
                transition: transform 0.15s ease, opacity 0.2s ease;
              }
              #vortex-yt-dl-btn:active {
                transform: scale(0.94);
              }
            `;
            injectCss('vortex-yt-cosmetic', ytCss);
            document.addEventListener('DOMContentLoaded', () => injectCss('vortex-yt-cosmetic', ytCss));

            if (YT_SHIELD) {
              let vortexDidMute = false;
              let lastAdSkipAt = 0;

              function sweepSponsoredNodes() {
                document.querySelectorAll(
                  'ytm-ad-slot-renderer, ad-slot-renderer, ytm-promoted-video-renderer, ytm-promoted-sparkles-web-renderer, ytm-promoted-sparkles-text-search-renderer, ytm-in-feed-ad-layout-renderer, ytm-search-pyv-renderer, ytm-companion-ad-renderer, ytm-enforcement-message-view-model'
                ).forEach(el => {
                  const slot = el.closest('ytm-rich-item-renderer, ytm-reel-video-renderer') || el;
                  slot.style.setProperty('display', 'none', 'important');
                });
                document.querySelectorAll('ytm-reel-video-renderer').forEach(reel => {
                  if (reel.querySelector('ytm-ad-slot-renderer, ad-slot-renderer, .ad-badge, [aria-label*="Sponsored" i]')) {
                    reel.style.setProperty('display', 'none', 'important');
                  }
                });
                // Remove anti-adblock dialogs automatically
                document.querySelectorAll('tp-yt-paper-dialog, ytm-confirm-dialog-renderer').forEach(dlg => {
                  const txt = (dlg.innerText || '');
                  if (/ad blocker|ad blockers are not allowed/i.test(txt)) {
                    dlg.remove();
                    const v = document.querySelector('video');
                    if (v && v.paused) v.play().catch(() => {});
                    if (window.VortexBridge) window.VortexBridge.onJsAdBlocked('anti-adblock-dismissed');
                  }
                });
              }

              function checkAndSkipAds() {
                const player = document.querySelector('#movie_player, .html5-video-player');
                const video = document.querySelector('video');
                const adActive = !!(player && (
                  player.classList.contains('ad-showing') ||
                  player.classList.contains('ad-interrupting') ||
                  player.querySelector('.ytp-ad-player-overlay-layout, .ytp-ad-preview-container, .ytp-ad-skip-button-slot')
                ));

                if (adActive) {
                  const skipBtn = document.querySelector(
                    '.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, .ytp-ad-skip-button-slot button, .videoAdUiSkipButton, button[aria-label*="Skip ad" i]'
                  );
                  if (skipBtn) skipBtn.click();
                  if (video) {
                    if (!video.muted) {
                      video.muted = true;
                      vortexDidMute = true;
                    }
                    if (Number.isFinite(video.duration) && video.duration > 0.2) {
                      video.currentTime = Math.max(0, video.duration - 0.05);
                    } else {
                      video.playbackRate = 16.0;
                    }
                  }
                  const now = Date.now();
                  if (now - lastAdSkipAt > 800) {
                    lastAdSkipAt = now;
                    if (window.VortexBridge) window.VortexBridge.onJsAdBlocked('yt-video-ad-skipped');
                  }
                } else if (video) {
                  if (video.playbackRate > 4.0) video.playbackRate = 1.0;
                  if (vortexDidMute) {
                    video.muted = false;
                    vortexDidMute = false;
                  }
                }

                const confirmBtn = document.querySelector('ytm-confirm-dialog-renderer button, tp-yt-paper-dialog #confirm-button button');
                if (confirmBtn && /continue watching/i.test(document.body?.innerText || '')) {
                  confirmBtn.click();
                }
              }

              window.__vortexForceSweepAds = function() {
                injectCss('vortex-yt-cosmetic', ytCss);
                sweepSponsoredNodes();
                checkAndSkipAds();
              };

              setInterval(checkAndSkipAds, 150);
              setInterval(sweepSponsoredNodes, 600);

              let adObsScheduled = false;
              const startYtObserver = () => {
                if (!document.documentElement) return;
                const ytObs = new MutationObserver(() => {
                  checkAndSkipAds();
                  if (!adObsScheduled) {
                    adObsScheduled = true;
                    setTimeout(() => { adObsScheduled = false; sweepSponsoredNodes(); }, 200);
                  }
                });
                ytObs.observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['class'] });
                sweepSponsoredNodes();
              };
              if (document.documentElement) startYtObserver();
              else document.addEventListener('DOMContentLoaded', startYtObserver);
            }
          }

          // 6. Floating Download MP4 button on YouTube watch & Shorts pages
          function isYoutubeVideoUrl() {
            const h = location.hostname;
            if (!/(^|\.)youtube\.com$|youtu\.be$/i.test(h)) return false;
            return location.pathname.startsWith('/watch') ||
                   location.pathname.startsWith('/shorts/') ||
                   location.pathname.startsWith('/live/');
          }

          function getVideoTitle() {
            const msTitle = (navigator.mediaSession && navigator.mediaSession.metadata && navigator.mediaSession.metadata.title)
              ? String(navigator.mediaSession.metadata.title).trim()
              : '';
            if (msTitle && msTitle.toLowerCase() !== 'youtube') return msTitle;

            const selectors = [
              'h2.slim-video-information-title',
              '.slim-video-information-title',
              'ytm-slim-video-metadata-section-renderer h2',
              'h1.ytd-watch-metadata yt-formatted-string',
              'ytm-reel-player-header-renderer .reel-player-header-title',
              '.reel-player-header-renderer h2',
              'meta[property="og:title"]',
              'meta[name="title"]'
            ];
            for (let i = 0; i < selectors.length; i++) {
              const el = document.querySelector(selectors[i]);
              if (!el) continue;
              const val = (el.tagName === 'META' ? el.getAttribute('content') : el.textContent) || '';
              const cleaned = val.trim();
              if (cleaned && cleaned.toLowerCase() !== 'youtube') return cleaned;
            }
            const docTitle = (document.title || '').replace(/\s*-\s*YouTube$/i, '').replace(/^\(\d+\)\s*/, '').trim();
            return (docTitle && docTitle.toLowerCase() !== 'youtube') ? docTitle : 'YouTube Video';
          }

          function getVideoPublisher() {
            const msArtist = (navigator.mediaSession && navigator.mediaSession.metadata && navigator.mediaSession.metadata.artist)
              ? String(navigator.mediaSession.metadata.artist).trim()
              : '';
            if (msArtist) return msArtist;

            const selectors = [
              'ytm-slim-owner-renderer .slim-owner-channel-name',
              '.slim-owner-channel-name',
              'ytm-slim-owner-renderer .ytm-badge-and-byline-item-byline',
              '#owner #channel-name a',
              '.ytd-channel-name a',
              'ytm-reel-player-header-renderer .reel-player-header-channel-name',
              'link[itemprop="name"]',
              'meta[itemprop="author"]'
            ];
            for (let i = 0; i < selectors.length; i++) {
              const el = document.querySelector(selectors[i]);
              if (!el) continue;
              const val = (el.tagName === 'META' || el.tagName === 'LINK') ? el.getAttribute('content') : el.textContent;
              const cleaned = (val || '').trim();
              if (cleaned) return cleaned;
            }
            return IS_YT ? 'YouTube' : location.hostname.replace(/^(www|m)\./i, '');
          }

          function getVideoId() {
            try {
              const u = new URL(location.href);
              if (u.searchParams.get('v')) return u.searchParams.get('v');
              if (u.pathname.startsWith('/shorts/')) return u.pathname.split('/shorts/')[1].split('/')[0];
              if (u.pathname.startsWith('/live/')) return u.pathname.split('/live/')[1].split('/')[0];
            } catch (e) {}
            return '';
          }

          function getVideoThumbnail() {
            try {
              const art = navigator.mediaSession && navigator.mediaSession.metadata && navigator.mediaSession.metadata.artwork;
              if (Array.isArray(art) && art.length > 0) {
                const sorted = art.slice().sort((a, b) => {
                  const aw = parseInt((a.sizes || '0').split('x')[0], 10) || 0;
                  const bw = parseInt((b.sizes || '0').split('x')[0], 10) || 0;
                  return bw - aw;
                });
                if (sorted[0] && sorted[0].src) return String(sorted[0].src);
              }
            } catch (e) {}
            const vid = getVideoId();
            if (vid) return 'https://i.ytimg.com/vi/' + vid + '/hqdefault.jpg';
            const og = document.querySelector('meta[property="og:image"]');
            return (og && og.getAttribute('content')) || '';
          }

          function updateDownloadButton() {
            const existing = document.getElementById('vortex-yt-dl-btn');
            if (!IS_YT || !isYoutubeVideoUrl()) {
              if (existing) existing.remove();
              return;
            }
            if (existing) return;
            const host = document.body || document.documentElement;
            if (!host) return;
            const btn = document.createElement('button');
            btn.id = 'vortex-yt-dl-btn';
            btn.type = 'button';
            btn.innerHTML = '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3v12"/><path d="m7 10 5 5 5-5"/><path d="M5 21h14"/></svg><span>MP4</span>';
            btn.addEventListener('click', (e) => {
              e.preventDefault();
              e.stopPropagation();
              if (window.VortexBridge) {
                window.VortexBridge.onRequestDownload(location.href, getVideoTitle(), getVideoId());
              }
            });
            host.appendChild(btn);
          }

          // 7. Bridge active video playback state to native Android MediaPlaybackService
          let lastActiveVideo = null;
          let lastStateKey = '';
          let lastReportAt = 0;

          function getActiveVideo() {
            const videos = Array.from(document.querySelectorAll('video'));
            if (videos.length === 0) return null;
            const playing = videos.find(v => !v.paused && !v.ended && v.readyState > 0);
            if (playing) {
              lastActiveVideo = playing;
              return playing;
            }
            if (lastActiveVideo && document.contains(lastActiveVideo)) {
              return lastActiveVideo;
            }
            const withDuration = videos.find(v => Number.isFinite(v.duration) && v.duration > 0);
            return withDuration || videos[0];
          }

          function reportMediaState(force) {
            const video = getActiveVideo();
            if (!video || !window.VortexBridge) return;
            const playing = !video.paused && !video.ended;
            const title = getVideoTitle();
            const artist = getVideoPublisher();
            const thumb = getVideoThumbnail();
            const duration = Number.isFinite(video.duration) && video.duration > 0 ? Math.floor(video.duration) : 0;
            const position = Number.isFinite(video.currentTime) && video.currentTime >= 0 ? Math.floor(video.currentTime) : 0;
            const key = playing + '|' + title + '|' + artist + '|' + duration + '|' + thumb;
            const now = Date.now();
            if (force || key !== lastStateKey || (playing && now - lastReportAt >= 1000)) {
              lastStateKey = key;
              lastReportAt = now;
              if (window.VortexBridge.onMediaStateChangedRich) {
                window.VortexBridge.onMediaStateChangedRich(playing, title, artist, location.hostname, duration, position, location.href, thumb);
              } else {
                window.VortexBridge.onMediaStateChanged(playing, title, location.hostname, duration, position, location.href);
              }
            }
          }

          window.__vortexMediaControl = function(action) {
            const video = getActiveVideo();
            if (!video) return;
            if (action === 'play') {
              video.play().catch(() => {});
            } else if (action === 'pause') {
              video.pause();
            } else if (action === 'toggle') {
              if (video.paused || video.ended) video.play().catch(() => {});
              else video.pause();
            } else if (action === 'fwd') {
              const target = Number.isFinite(video.duration) && video.duration > 0
                ? Math.min(video.duration, video.currentTime + 10)
                : video.currentTime + 10;
              video.currentTime = target;
            } else if (action === 'rew') {
              video.currentTime = Math.max(0, video.currentTime - 10);
            } else if (action && action.startsWith('seek:')) {
              const sec = parseFloat(action.slice(5));
              if (Number.isFinite(sec) && sec >= 0) {
                video.currentTime = Number.isFinite(video.duration) && video.duration > 0
                  ? Math.min(video.duration, sec)
                  : sec;
              }
            }
            setTimeout(() => reportMediaState(true), 80);
          };

          ['play', 'playing', 'pause', 'ended', 'seeked', 'durationchange', 'loadedmetadata'].forEach(evtName => {
            document.addEventListener(evtName, (e) => {
              if (e.target && e.target.tagName === 'VIDEO') {
                lastActiveVideo = e.target;
                reportMediaState(true);
              }
            }, true);
          });
          document.addEventListener('timeupdate', (e) => {
            if (e.target && e.target.tagName === 'VIDEO' && Date.now() - lastReportAt >= 1000) {
              lastActiveVideo = e.target;
              reportMediaState(false);
            }
          }, true);

          window.__vortexUpdateUi = function() {
            updateDownloadButton();
            if (IS_YT && window.VortexBridge && isYoutubeVideoUrl()) {
              window.VortexBridge.onVideoDetected(location.href, getVideoTitle(), getVideoId());
            } else if (window.VortexBridge && IS_YT) {
              window.VortexBridge.onVideoCleared();
            }
            reportMediaState(true);
          };

          let lastHref = location.href;
          setInterval(() => {
            if (location.href !== lastHref) {
              lastHref = location.href;
              window.__vortexUpdateUi();
            } else {
              updateDownloadButton();
            }
            reportMediaState(false);
          }, 1000);

          document.addEventListener('DOMContentLoaded', () => {
            window.__vortexUpdateUi();
          });
          window.__vortexUpdateUi();
        })();
    """.trimIndent()
}
