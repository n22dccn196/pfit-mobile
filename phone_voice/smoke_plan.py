import smoke_agent as s
d=s.data
d.update(mode='plan',goal="Tap Increment once",package='local.pfit.counter',apps=[],tree=[dict(id=0,text='Counter = 0'),dict(id=1,text="Increment",click=True)])
a=s.request()
assert a['op']=='tap' and a['target']==1 and a['mode']=='plan'
d.update(history=[dict(op="tap",target=1,result="accepted")],plan=a["plan"])
d['tree'][0]['text']="Counter = 1"
d["previous_labels"]=a.get("previous_labels",[])
d["history"][0]["element"]={"text":"Increment","click":True}
b=s.request();print(b["op"]); assert b["op"]=="done"
