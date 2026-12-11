const {chromium}=require('/home/zyin/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules/playwright')
const fs=require('fs'),path=require('path'),http=require('http')
const [phase]=process.argv.slice(2), out='/home/zyin/dev/momento/docs/work_log/momento_refactor/period_locate', dist=path.resolve('dist/frontend')
const shots=(name)=>path.join(out,phase+'_'+name)
const temp=fs.mkdtempSync(path.join(process.env.TMPDIR,'t51web-'))
const items=Array.from({length:64},(_,i)=>({id:i+1,filename:'sample-'+(i+1)+'.png',originalFilename:'sample-'+(i+1)+'.png',mediaType:i===32?'video':'image',mimeType:i===32?'video/mp4':'image/png',createdAt:'2026-12-01T00:00:00Z',dateTaken:'2026-12-01T00:00:00Z',width:240,height:180,gpsLatitude:null,gpsLongitude:null,gpsAltitude:null,fileSize:100,durationSeconds:10,assetVersion:'sample-v1'}))
const server=http.createServer((req,res)=>{const name=new URL(req.url,'http://localhost').pathname; const file=path.join(dist,name.startsWith('/assets/')||name.startsWith('/brand/')||name.includes('.')?name:'index.html');if(!fs.existsSync(file)){res.writeHead(404).end();return}res.setHeader('Content-Type',({'.html':'text/html','.js':'text/javascript','.css':'text/css','.svg':'image/svg+xml'})[path.extname(file)]||'application/octet-stream');fs.createReadStream(file).pipe(res)})
;(async()=>{await new Promise(r=>server.listen(0,'127.0.0.1',r));const origin='http://127.0.0.1:'+server.address().port;let browser
try{browser=await chromium.launch({executablePath:'/home/zyin/.cache/ms-playwright/chromium-1234/chrome-linux64/chrome',args:['--no-sandbox']})
for(const [device,width,height,scale] of [['mobile',390,844,3],['desktop',1440,900,1]]){
const ctx=await browser.newContext({viewport:{width,height},deviceScaleFactor:scale,recordVideo:{dir:temp,size:{width,height}},reducedMotion:'no-preference'})
const page=await ctx.newPage();page.setDefaultTimeout(9000)
await page.route('**/*',async r=>{const url=new URL(r.request().url()),p=url.pathname
 if(url.origin!==origin)return r.abort()
 if(!p.startsWith('/api/')&&!p.startsWith('/sample-video'))return r.continue()
 const id=Number(p.match(/media\/(\d+)\//)?.[1])
 if(id){return r.fulfill({contentType:'image/svg+xml',body:'<svg xmlns="http://www.w3.org/2000/svg" width="240" height="180"><rect width="240" height="180" fill="hsl('+((id*47)%360)+' 80% 42%)"/></svg>'})}
 if(p==='/sample-video')return r.fulfill({contentType:'video/mp4',path:'tests/common/resources/media/fragmented-preview.mp4'})
 let json={}
 if(p.endsWith('/user/get'))json={id:1,username:'fixture',role:'admin',isActive:true}
 if(p.endsWith('/timeline/list'))json={groups:[{date:'2026-12-01',media:items}],hasOlder:false,hasNewer:false,nextCursor:null,previousCursor:null}
 if(p.endsWith('/markers'))json={markers:[{label:'2026-12',anchorDate:'2026-12-01'}]}
 if(p.endsWith('/get-batch')){await new Promise(r=>setTimeout(r,120));json={items:items.filter(m=>r.request().postDataJSON().ids.includes(m.id))}}
 if(p.endsWith('/access-ticket'))json={url:'/sample-video',expiresAt:'2027-01-01'}
 if(p.endsWith('/map/version'))json={mapVersion:'1'}
 if(p.endsWith('/map/clusters'))json={mapVersion:'1',clusters:[],totalCount:0}
 return r.fulfill({json})
})
page.on('pageerror',e=>console.log(e.message))
await page.goto(origin+'/timeline')
const menu=page.getByRole('button',{name:/Group timeline by period/})
if(device==='mobile')for(const name of ['Day','Year','Day']){
 await menu.click();await page.getByRole('menuitemradio',{name:new RegExp(name,'i')}).click();await menu.click()
 await page.screenshot({path:shots('web_mobile_period_'+name.toLowerCase()+'.png')});await page.getByRole('button',{name:'Close grouping menu'}).click({position:{x:2,y:2}})
}
await page.goto(origin+'/map');await page.getByRole('button',{name:/locate me/i}).waitFor();await page.screenshot({path:shots('web_'+device+'_map_locate.png')})
await page.goto(origin+'/timeline')
await page.waitForTimeout(800);console.log((await page.locator('body').innerText()).slice(-650),await page.locator('[data-media-id]').count());const tile=page.locator('[data-media-id="31"]');await tile.scrollIntoViewIfNeeded();await page.waitForTimeout(500)
for(const run of ['grid','warm']){
await tile.click()
const region=page.getByRole('region',{name:'Media thumbnails'})
await region.waitFor()
await page.waitForFunction(()=>{const imgs=[...document.querySelectorAll('[aria-label="Media thumbnails"] img')];return imgs.length&&imgs.every(i=>i.complete&&i.naturalWidth)})
const base='web_'+device+'_viewer_nav_'+run
await page.evaluate(()=>{const strip=document.querySelector('[aria-label="Media thumbnails"]');const seen=new Set();window.frameData={frames:[],mutations:[]};window.sampling=true
const obs=new MutationObserver(m=>{for(const e of m)window.frameData.mutations.push([performance.now(),e.target.parentElement?.ariaLabel,e.oldValue,e.target.getAttribute('src')])})
obs.observe(strip,{subtree:true,attributes:true,attributeFilter:['src'],attributeOldValue:true})
function frame(t){if(!window.sampling){obs.disconnect();return}const cells=[...strip.querySelectorAll('img')].map(img=>{const rect=img.getBoundingClientRect(),key=img.parentElement.ariaLabel;const ready=!!img.getAttribute('src')&&img.complete&&img.naturalWidth>0;const lost=seen.has(key)&&!ready;if(ready)seen.add(key);return [key,!!img.getAttribute('src'),img.complete,img.naturalWidth,rect.x,rect.width,lost]});window.frameData.frames.push([t,cells]);requestAnimationFrame(frame)} requestAnimationFrame(frame)})
const dir=shots(base+'_frames');fs.mkdirSync(dir,{recursive:true})
const cdp=await ctx.newCDPSession(page);let ix=0;cdp.on('Page.screencastFrame',async e=>{fs.writeFileSync(path.join(dir,String(++ix).padStart(4,'0')+'.jpg'),Buffer.from(e.data,'base64'));await cdp.send('Page.screencastFrameAck',{sessionId:e.sessionId}).catch(()=>{})})
await cdp.send('Page.startScreencast',{format:'jpeg',quality:72,maxWidth:width,maxHeight:height})
await page.getByRole('button',{name:'Next media'}).click()
for(const key of ['ArrowRight','ArrowRight','ArrowLeft','ArrowRight','ArrowLeft']){await page.keyboard.press(key);await page.waitForTimeout(110)}
await region.getByRole('button',{name:'View media 31',exact:true}).click();await page.waitForTimeout(500)
await cdp.send('Page.stopScreencast');await cdp.detach()
fs.writeFileSync(shots(base+'_framelog.json'),JSON.stringify(await page.evaluate(()=>{window.sampling=false;return window.frameData})))
await page.screenshot({path:shots('web_'+device+'_viewer_still.png')})
await page.getByRole('button',{name:'Close viewer'}).click()
}
const v=page.video();await ctx.close();await v.saveAs(shots('web_'+device+'_viewer_nav.webm'));console.log('captured '+device)
}
}finally{await browser?.close();server.close();fs.rmSync(temp,{recursive:true,force:true})}
})().catch(e=>{console.error(e.message);process.exitCode=1})
