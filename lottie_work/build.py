import base64, io, json
from PIL import Image, ImageDraw, ImageFont

S=0.8  # scale from the 1920 design to a 1080-wide composition
CW,CH=1080,700
FPS=30
def b64(img):
    buf=io.BytesIO(); img.save(buf,'PNG'); return 'data:image/png;base64,'+base64.b64encode(buf.getvalue()).decode()

def text_img(txt,font,fill,spacing=0):
    dummy=ImageDraw.Draw(Image.new('RGBA',(10,10)))
    w=int(sum(dummy.textlength(c,font=font)+spacing for c in txt))+8
    asc,desc=font.getmetrics(); h=asc+desc+8
    im=Image.new('RGBA',(w,h),(0,0,0,0)); d=ImageDraw.Draw(im)
    x=4
    for c in txt:
        d.text((x,4),c,font=font,fill=fill); x+=d.textlength(c,font=font)+spacing
    return im

mont=ImageFont.truetype('Montserrat-Bold.ttf',int(124*S))
try: mont.set_variation_by_name('Bold')
except Exception as e: print('var',e)
pop=ImageFont.truetype('Poppins-MediumItalic.ttf',int(46*S))

logo=Image.open('../logo_transparent.png').convert('RGBA')
LW=int(300*S); LH=int(logo.height*LW/logo.width)
logo=logo.resize((LW*2,LH*2),Image.LANCZOS)   # keep 2x detail
name=text_img('Federal Bank',mont,(11,58,126,255),spacing=1)
tag=text_img('Your perfect banking partner',pop,(47,95,168,255),spacing=1.5)

gap=int(56*S)
NW,NH=name.size; TW,TH=tag.size
rightW=max(NW,TW)
total=LW+gap+rightW
x0=(CW-total)/2
cy=CH*0.46
colH=NH+int(4*S)+int(6*S)+int(18*S)+TH
colTop=cy-colH/2
logo_c=(x0+LW/2,cy)
name_pos=(x0+LW+gap, colTop)               # top-left
line_pos=(x0+LW+gap+4, colTop+NH+int(4*S)) # top-left
line_w=NW-8; line_h=int(6*S)
tag_pos=(x0+LW+gap, colTop+NH+int(4*S)+line_h+int(18*S))

def kf(t,s,ease=True):
    d={"t":t,"s":s}
    if ease:
        d["i"]={"x":[0.2],"y":[1]}; d["o"]={"x":[0.2],"y":[0]}
    return d
def lin(t,s): return {"t":t,"s":s}
def anim(frames): return {"a":1,"k":frames}
def stat(v): return {"a":0,"k":v}
def bez(frames,dim):
    out=[]
    for i,(t,s) in enumerate(frames):
        d={"t":t,"s":s}
        if i<len(frames)-1:
            d["i"]={"x":[0.16]*dim,"y":[1]*dim}; d["o"]={"x":[0.3]*dim,"y":[0]*dim}
        out.append(d)
    return {"a":1,"k":out}

F=lambda sec:int(round(sec*FPS))
logo_in=(F(0.3),F(1.9))
name_in=(F(1.7),F(2.8))
line_in=(F(2.6),F(3.5))
tag_in=(F(3.0),F(3.9))
END=F(6.2)

def img_layer(ind,ref,w,h,pos,anchor,opacity,posanim=None,rot=None,scale=100):
    ks={"o":opacity,"r":rot or stat(0),"p":posanim or stat([pos[0],pos[1],0]),
        "a":stat([anchor[0],anchor[1],0]),"s":stat([scale,scale,100])}
    return {"ddd":0,"ind":ind,"ty":2,"nm":ref,"refId":ref,"sr":1,"ks":ks,"ao":0,"ip":0,"op":END,"st":0,"bm":0}

layers=[]
# tagline (top)
layers.append(img_layer(1,"tag",TW,TH,tag_pos,(0,0),
    bez([(tag_in[0],[0]),(tag_in[1],[100])],1),
    posanim=bez([(tag_in[0],[tag_pos[0],tag_pos[1]+18,0]),(tag_in[1],[tag_pos[0],tag_pos[1],0])],3)))
# orange line (shape layer, anchor at left)
line_layer={"ddd":0,"ind":2,"ty":4,"nm":"line","sr":1,
  "ks":{"o":stat(100),"r":stat(0),"p":stat([line_pos[0],line_pos[1],0]),"a":stat([0,0,0]),
        "s":bez([(line_in[0],[0,100,100]),(line_in[1],[100,100,100])],3)},
  "ao":0,"shapes":[{"ty":"gr","it":[
      {"ty":"rc","d":1,"s":stat([line_w,line_h]),"p":stat([line_w/2,line_h/2]),"r":stat(line_h/2)},
      {"ty":"fl","c":stat([0.9490,0.7216,0.0196,1]),"o":stat(100),"r":1},
      {"ty":"tr","p":stat([0,0]),"a":stat([0,0]),"s":stat([100,100]),"r":stat(0),"o":stat(100),"sk":stat(0),"sa":stat(0)}],"nm":"g"}],
  "ip":0,"op":END,"st":0,"bm":0}
layers.append(line_layer)
# name
layers.append(img_layer(3,"name",NW,NH,name_pos,(0,0),
    bez([(name_in[0],[0]),(name_in[1],[100])],1),
    posanim=bez([(name_in[0],[name_pos[0]-70,name_pos[1],0]),(name_in[1],[name_pos[0],name_pos[1],0])],3)))
# logo (anchor center, slides from the right with a small rotation)
start_x=CW+LW
layers.append(img_layer(4,"logo",LW,LH,logo_c,(LW,LH),  # anchor in 2x px
    bez([(logo_in[0],[0]),(F(0.5),[100])],1),
    posanim=bez([(logo_in[0],[start_x,cy,0]),(logo_in[1],[logo_c[0],cy,0])],3),
    rot=bez([(logo_in[0],[8]),(logo_in[1],[0])],1),scale=50))
# white background
layers.append({"ddd":0,"ind":5,"ty":1,"nm":"bg","sr":1,"ks":{"o":stat(100),"r":stat(0),"p":stat([CW/2,CH/2,0]),"a":stat([CW/2,CH/2,0]),"s":stat([100,100,100])},
  "ao":0,"sw":CW,"sh":CH,"sc":"#ffffff","ip":0,"op":END,"st":0,"bm":0})

assets=[
 {"id":"logo","w":LW*2,"h":LH*2,"u":"","p":b64(logo),"e":1},
 {"id":"name","w":NW,"h":NH,"u":"","p":b64(name),"e":1},
 {"id":"tag","w":TW,"h":TH,"u":"","p":b64(tag),"e":1}]
comp={"v":"5.7.4","fr":FPS,"ip":0,"op":END,"w":CW,"h":CH,"nm":"federal_intro","ddd":0,"assets":assets,"layers":layers}
json.dump(comp,open('../federal_intro.json','w'),separators=(',',':'))
print('ok',CW,CH,'frames',END,'logo',LW,LH,'name',NW,NH,'tag',TW,TH)
