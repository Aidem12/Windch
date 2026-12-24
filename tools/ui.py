import sys,xml.etree.ElementTree as E
sys.stdout.reconfigure(encoding='utf-8')
for n in E.parse(sys.argv[1]).iter('node'):
    if n.get('text') or n.get('content-desc'): print(n.get('text'),'|',n.get('content-desc'),'|',n.get('resource-id').split('/')[-1],'|',n.get('bounds'),'| checked='+n.get('checked'))
