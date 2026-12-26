import sys,xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
labels=[n.attrib.get("text","") or n.attrib.get("content-desc","") for n in root.iter("node")]
joined="\n".join(labels)
if sys.argv[2]=="home":
    for expected in ("小迪影视","首页","电影","剧集","综艺","搜索","我的","最近更新 · 电影"):
        assert expected in labels,(expected,joined)
    assert "推荐首页 ·" not in joined and "目录成功" not in joined,joined
    assert "远山来信" in joined or "潮汐边缘" in joined,joined
    import re
    def left(label):
        n=next(n for n in root.iter("node") if n.attrib.get("text")==label)
        return int(re.findall(r"\d+",n.attrib["bounds"])[0])
    assert left("搜索") < left("首页") < left("电影") < left("剧集") < left("综艺"), joined
elif sys.argv[2]=="history":
    assert "继续观看" in labels,joined
    assert "城市漫游者" in joined,joined
elif sys.argv[2]=="detail":
    assert "播放线路" in labels,joined
    assert "第1集" in labels,joined
elif sys.argv[2]=="search":
    assert "6 部" in joined and "12 条" in joined and "2/2 源响应" in joined and "6 页" in joined,joined
elif sys.argv[2]=="candidates":
    for label in ("如意","非凡","速播","极速"):
        node=next((n for n in root.iter("node") if n.get("text","").startswith(label+" · 目录检索通过")),None)
        assert node is not None,joined
        assert node.get("checked")=="false",joined
print(sys.argv[2],"native view assertions passed")
