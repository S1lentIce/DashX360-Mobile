"""Convert original DashX360 WPF Metro views to a native Android scene description.
No artwork is copied into the APK. The user imports their own upstream ZIP.
"""
import argparse
import json
import re
from pathlib import Path
import xml.etree.ElementTree as ET
import urllib.parse

PIN = "7d92705cf2131e6159120cfa5ae10736ddfabf68"
TABS = ("Bing", "Home", "Social", "Media", "Games", "Music", "Apps", "Settings")
NS = "{http://schemas.microsoft.com/winfx/2006/xaml}"

def tag(e):
    return e.tag.rsplit("}", 1)[-1]

def num(e, key, default=0):
    try:
        return float(e.get(key, default))
    except (ValueError, TypeError):
        return default

def color(e, attr, default):
    v = e.get(attr, "")
    return v if re.fullmatch(r"#[0-9A-Fa-f]{6,8}", v) else default

def pos(e, axis):
    return num(e, "Canvas."+axis, num(e, axis))

def title(value):
    if not value.startswith("{"):
        return value
    m = re.search(r"ConverterParameter=[^|}]+\|([^}]+)", value)
    return m.group(1).split("|")[0] if m else ""

def asset(value):
    m = re.search(r"Assets/[^,|}]+\.(?:png|jpg|jpeg|webp|bmp)", value, re.I)
    return urllib.parse.unquote(m.group(0)) if m else ""

def margin(e):
    try:
        a = [float(x) for x in e.get("Margin", "0").split(",")]
        return a if len(a)==4 else [a[0]]*4 if len(a)==1 else [0]*4
    except ValueError:
        return [0]*4

def view(root):
    canvas = next(e for e in root.iter() if tag(e)=="Canvas" and e.get("Name")=="DashboardCanvas")
    tiles=[]
    art=[]
    def walk(node, x=0, y=0, sx=1, sy=1, cell=None):
        if node.get("Visibility")=="Collapsed" or node.get("Opacity")=="0":
            return
        t=tag(node)
        x += pos(node,"Left")*sx
        y += pos(node,"Top")*sy
        if t=="UniformGrid":
            tf=next((z for z in node.iter() if tag(z)=="ScaleTransform"),None)
            dx=num(tf,"ScaleX",1) if tf is not None else 1
            dy=num(tf,"ScaleY",1) if tf is not None else 1
            cols=int(num(node,"Columns",1))
            rows=int(num(node,"Rows",1))
            w=num(node,"Width")*sx*dx/cols
            h=num(node,"Height")*sy*dy/rows
            for i,z in enumerate(z for z in node if tag(z)=="Button"):
                walk(z,x+(i%cols)*w,y+(i//cols)*h,sx*dx,sy*dy,(w,h))
            return
        if t=="Button":
            w,h=cell or (num(node,"Width")*sx,num(node,"Height")*sy)
            if w<=0 or h<=0: return
            labels=[]
            images=[]
            shapes=[]
            grid=next((z for z in node if tag(z)=="Grid"),node)
            bg=color(grid,"Background","#FF028D02")
            grad=next((z for z in grid if tag(z) in ("Panel.Background","Grid.Background")),None)
            if grad is not None:
                stops=[z.get("Color") for z in grad.iter() if tag(z)=="GradientStop"]
                if stops: bg=stops[len(stops)//2]
            for z in grid.iter():
                k=tag(z)
                if k=="TextBlock":
                    v=title(z.get("Text",""))
                    if v:
                        labels.append(dict(text=v,size=num(z,"FontSize",18)*sy,color=color(z,"Foreground","#FFFFFFFF"),
                            vertical=z.get("VerticalAlignment","Bottom"),horizontal=z.get("HorizontalAlignment","Left"),
                            margin=[a*sx if i%2==0 else a*sy for i,a in enumerate(margin(z))]))
                if k=="Image":
                    p=asset(z.get("Source",""))
                    if p:
                        crop=re.search(r"ConverterParameter=(\d+;\d+;\d+;\d+)",z.get("Source",""))
                        images.append(dict(path=p,w=num(z,"Width",w/sx)*sx,h=num(z,"Height",h/sy)*sy,
                            vertical=z.get("VerticalAlignment","Center"),horizontal=z.get("HorizontalAlignment","Center"),
                            margin=[a*sx if i%2==0 else a*sy for i,a in enumerate(margin(z))],
                            stretch=z.get("Stretch","Uniform"),crop=[int(a) for a in crop.group(1).split(";")] if crop else []))
            cmd=node.get("CommandParameter") or node.get("Command","").replace("{Binding ","").rstrip("}")
            if not labels and not images: return
            tiles.append(dict(x=x,y=y,w=w,h=h,bg=bg,labels=labels,images=images,command=cmd))
            return
        if t=="Image":
            p=asset(node.get("Source",""))
            if p: art.append(dict(path=p,x=x,y=y,w=num(node,"Width")*sx,h=num(node,"Height")*sy))
            return
        if t=="TextBlock":
            v=title(node.get("Text",""))
            if v: art.append(dict(text=v,x=x,y=y,size=num(node,"FontSize",19)*sy))
            return
        for z in node:
            if "." not in tag(z):
                walk(z,x,y,sx,sy)
    walk(canvas)
    return dict(tiles=tiles,art=art)

def main():
    p=argparse.ArgumentParser()
    p.add_argument("source",type=Path)
    p.add_argument("output",type=Path)
    a=p.parse_args()
    tabs={n.lower():view(ET.parse(a.source/"views"/"tabs"/(n+"TabView.xaml")).getroot()) for n in TABS}
    assert len(tabs["home"]["tiles"])>=6 and len(tabs["games"]["tiles"])>=4
    main=ET.parse(a.source/"XboxMetroLauncher"/"MainWindow.xaml").getroot()
    headers=[]
    for e in main.iter():
        if tag(e)=="Button" and e.get("Style")=="{StaticResource TabButtonStyle}" and e.get("Content") in ("bing","home","social","video","games","music","apps","settings"):
            headers.append(dict(text=e.get("Content"),x=pos(e,"Left"),w=num(e,"Width")))
    assert len(headers)==8, headers
    theme=ET.parse(a.source/"themes"/"MetroTheme.xaml").getroot()
    brush=next(e for e in theme if e.get(NS+"Key")=="DashboardBackgroundBrush")
    stops=[dict(color=e.get("Color"),offset=float(e.get("Offset"))) for e in brush]
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(dict(upstream=PIN,headers=headers,background=stops,tabs=tabs),ensure_ascii=False),encoding="utf-8")
    print("Imported:", {k:len(v["tiles"]) for k,v in tabs.items()})

if __name__=="__main__":
    main()
