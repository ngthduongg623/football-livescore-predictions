const fs=require('fs'),{chromium}=require(require.resolve('playwright',{paths:[__dirname, __dirname+'/../../frontend']}))
const dir=__dirname+'/'
;(async()=>{let b=await chromium.launch()
try{let p=await b.newPage(),tiles=[]
async function render(s,w,h,fn){
await p.setViewportSize({width:w,height:h})
await p.setContent('<style>body{margin:0}svg{display:block} @page {size:'+w+'px '+h+'px;margin:0}</style>'+s)
await p.pdf({path:fn,printBackground:true,preferCSSPageSize:true})
}
for(let n of fs.readdirSync(dir).filter(n=>n.endsWith('.svg'))){
let a=n.slice(0,-4),s=fs.readFileSync(dir+n,'utf8').replace(/^[\s\S]*?<svg /,'<svg '),[,w,h]=s.match(/viewBox="0 0 (\d+) (\d+)/)
if(s.includes('Syntax Error')||s.includes('An error has occured'))throw Error(n)
if(a.startsWith('uml-class-'))tiles[Number(a.slice(10))]=s
if(!fs.existsSync(dir+a+'.pdf')||fs.statSync(dir+n).mtime>fs.statSync(dir+a+'.pdf').mtime)await render(s,+w,+h,dir+a+'.pdf')}
let titles=['Giao diện và các điểm vào','Trận đấu, bảng xếp hạng và mô phỏng','Tìm kiếm, hồ sơ và phong độ','Đăng ký và khôi phục tài khoản','Đăng nhập và kiểm soát phiên','Lịch và lựa chọn cá nhân','Đồng bộ, hạn mức và chuyển nguồn','Nhập và công bố dữ liệu','Sự kiện, hộp tin và tùy chọn','Thông báo đẩy và bản tin khách','Khởi động và dịch vụ dùng chung','Liên kết giữa các nhóm lớp']
let body=[12,1,2,3,4,5,6,7,8,9,10,11].map((v,i)=>'<article><h2>'+titles[v-1]+'</h2>'+tiles[v].replace(/id="([^"]+)"/g,'id="p'+v+'-$1"').replace(/url\(#/g,'url(#p'+v+'-')+'</article>').join('')
await render('<style>body{background:#e7eff2;color:#173855;font-family:Arial}h1{margin:0;padding:26px;font-size:42px}main{display:grid;grid-template-columns:repeat(3,1fr);gap:20px;padding:10px 20px}article{background:white;height:1060px}h2{text-align:center;margin:16px 0;font-size:27px}svg{margin:auto;width:795px!important;height:975px!important}</style><h1>Scoreboard · Biểu đồ lớp toàn ứng dụng</h1><main>'+body+'</main>',2520,4440,dir+'../Classes-Scoreboard.pdf')
}finally{await b.close()}})()
