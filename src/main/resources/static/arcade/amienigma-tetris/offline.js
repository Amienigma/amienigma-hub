
// Offline Arcade shim: server actions -> localStorage. No network.
(function(){
  var origFetch = window.fetch ? window.fetch.bind(window) : null;
  function jsonResp(obj){ return Promise.resolve(new Response(JSON.stringify(obj),{status:200,headers:{'Content-Type':'application/json'}})); }
  function load(k,d){ try{ var v=localStorage.getItem(k); return v?JSON.parse(v):d; }catch(e){ return d; } }
  function save(k,v){ try{ localStorage.setItem(k,JSON.stringify(v)); }catch(e){} }
  window.fetch = function(url, opts){
    var u = String(url && url.url ? url.url : url);
    if (u.indexOf('actions') !== -1 && opts && opts.body) {
      var req; try{ req = JSON.parse(opts.body); }catch(e){ req = {}; }
      var a = req.action, args = req.args || {};
      if (a === 'listScores') {
        var scores = load('arcade-tetris-scores', []);
        scores.sort(function(x,y){ return y.score-x.score || y.id-x.id; });
        return jsonResp({scores: scores.slice(0, args.limit || 10)});
      }
      if (a === 'submitScore') {
        var s = load('arcade-tetris-scores', []);
        var row = {id: Date.now(), name: String(args.name||'amienigma').slice(0,24),
          score: args.score|0, lines: args.lines|0, level: Math.max(1,args.level|0),
          created_at: new Date().toISOString()};
        s.push(row); save('arcade-tetris-scores', s);
        var sorted = s.slice().sort(function(x,y){ return y.score-x.score || y.id-x.id; });
        return jsonResp({id: row.id, rank: sorted.findIndex(function(r){return r.id===row.id;})+1});
      }
      if (a === 'getSave') {
        var sv = load('arcade-evan-save', null);
        return jsonResp(sv ? {stateJson: sv.stateJson, updatedAt: sv.updatedAt}
                           : {stateJson: null, updatedAt: null});
      }
      if (a === 'putSave') {
        save('arcade-evan-save', {stateJson: args.stateJson, updatedAt: new Date().toISOString()});
        return jsonResp({ok: true});
      }
      if (a === 'resetSave') {
        try{ localStorage.removeItem('arcade-evan-save'); }catch(e){}
        return jsonResp({ok: true});
      }
      return jsonResp({});
    }
    if (origFetch) return origFetch(url, opts);
    return Promise.reject(new Error('offline'));
  };
})();

