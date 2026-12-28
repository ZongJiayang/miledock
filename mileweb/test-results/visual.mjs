import { chromium } from '@playwright/test'
import { pathToFileURL } from 'node:url'
const browser=await chromium.launch({channel:'chrome'})
const original=pathToFileURL('/Users/zjy/Downloads/MileDock-Home-V9 (1).html').href
const app=process.env.MILE_URL||'http://127.0.0.1:5173/'
const checks=['.top','.top .wrap','nav','#hero','#now','#q','#deskStage9','.launch','.marketShell8','.market8 .card','.studioTop8','.maker7','.studioPanel8','.spaceCard']
for (const [width,height] of [[1440,900],[390,844]]) {
 for(const [source,base,hash] of [['v9',original,'#'],['app',app,'#/']]){
 const ctx=await browser.newContext({viewport:{width,height},colorScheme:'light',reducedMotion:'reduce',locale:'zh-CN'})
 const page=await ctx.newPage()
 page.on('console',m=>{if(m.type()==='error'||m.type()==='warning')console.log(source,m.type(),m.text().slice(0,200))})
 page.on('pageerror',e=>console.log('ERROR',e.message))
 await page.mouse.move(width-15,height-15)
 await page.clock.setFixedTime(new Date('2026-12-24T08:35:00Z'))
 for(const path of ['home','explore','studio','space']){
 await page.goto(base+hash+path)
 await page.waitForSelector({home:'.launch',explore:'.market8 .card',studio:'.studio8',space:'.spaceCard'}[path], {timeout:8000})
 await page.waitForTimeout(140)
 const metrics=await page.evaluate(sels=>Object.fromEntries(sels.flatMap(sel=>{const el=document.querySelector(sel);if(!el||!el.offsetHeight)return [];const {x,y,width,height}=el.getBoundingClientRect();return [[sel,[x,y,width,height].map(Math.round)]]})),checks)
 console.log(width,source,path,JSON.stringify(metrics))
 await page.screenshot({path:'test-results/v9/'+source+width+path+'.png'})
 }
 await ctx.close()
 }
}
await browser.close()
