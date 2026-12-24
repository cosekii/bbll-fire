"""Draws the Huomu icon and banner; `python3 icon.py` writes the PNGs next to this file."""
import subprocess, tempfile, os
F="M50 6C54 24 78 36 78 62C78 80 66 94 50 94C34 94 22 80 22 62C22 50 29 42 35 34C36 43 39 47 43 49C41 32 44 18 50 6Z"
G='<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FFB02E"/><stop offset=".5" stop-color="#FF6B2C"/><stop offset="1" stop-color="#EE2F55"/></linearGradient></defs>'
def tv(ink, eye):
    e=lambda x:f'<g transform="translate({x} 45) scale(.21)"><path d="{F}" fill="{eye}"/></g>'
    return (f'<g fill="none" stroke="{ink}" stroke-width="7.5" stroke-linecap="round" stroke-linejoin="round"><path d="M34 15L45 27M66 15L55 27"/>'
            f'<rect x="13" y="28" width="74" height="55" rx="15"/><path d="M42 70Q46 75 50 70Q54 75 58 70" stroke-width="4.5"/></g>'+e(23.5)+e(55.5))
SQ=lambda bg,rx:f'<rect width="100" height="100" rx="{rx}" fill="{bg}"/>'
def svg(b,w,h,vb="0 0 100 100"): return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{vb}" width="{w}" height="{h}" style="display:block">{G}{b}</svg>'
mark=lambda s:f'<g transform="translate({50-50*s} {50-49*s}) scale({s})">{tv("#fff","#fff")}</g>'
# Fire OS puts a sideloaded app's square icon on a fixed grey 16:9 tile, so this one fades out into it.
GLOW=('<defs><radialGradient id="r"><stop offset="0" stop-color="#FF7A2C"/><stop offset=".55" stop-color="#FF6B2C" stop-opacity=".92"/>'
      '<stop offset="1" stop-color="#EE2F55" stop-opacity="0"/></radialGradient></defs><circle cx="50" cy="50" r="50" fill="url(#r)"/>')
OUT={
 'artwork':(512,512,svg(mark(.62),512,512)),
 'ic_launcher':(512,512,svg(GLOW+mark(.62),512,512)),
 'ic_launcher_round':(512,512,svg(SQ("url(#g)",50)+mark(.62),512,512)),
 'ic_launcher_tv':(640,360,svg('<rect width="640" height="360" fill="url(#g)"/><g transform="translate(62 72) scale(2.15)">'+tv("#fff","#fff")+'</g><g fill="#fff" font-family="PingFang SC"><text x="306" y="194" font-size="124" font-weight="600" letter-spacing="6">火幕</text><text x="312" y="256" font-size="46" font-weight="500" letter-spacing="1">BBLL Fire</text></g>',640,360,"0 0 640 360")),
}
def shot(html,w,h,out):
    d=tempfile.mkdtemp(); p=d+'/p.html'; open(p,'w').write('<meta charset=utf8><style>body{margin:0}</style>'+html)
    subprocess.run(["/Applications/Google Chrome.app/Contents/MacOS/Google Chrome","--headless","--disable-gpu","--user-data-dir="+d,"--hide-scrollbars","--default-background-color=00000000",f"--window-size={w},{h}","--screenshot="+out,"file://"+p],check=True,stderr=subprocess.DEVNULL,timeout=50)
here=os.path.dirname(os.path.abspath(__file__))
if __name__=="__main__":
    for n,(w,h,s) in OUT.items(): shot(s,w,h,f"{here}/{n}.png")
