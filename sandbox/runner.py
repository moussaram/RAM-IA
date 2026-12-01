"""Standalone isolated execution service. Deploy separately from the RAM IA API.

Requires a dedicated Docker host. Never mount host paths or Docker socket into
user containers. The runner itself needs Docker socket access and must therefore
run on a disposable, isolated worker host with no production secrets.
"""
from __future__ import annotations
import hashlib, hmac, json, os, re, time, uuid
from fastapi import FastAPI, Header, HTTPException, Request
from pydantic import BaseModel, Field
import docker
from docker.errors import DockerException, ContainerError, ImageNotFound

SECRET=os.environ.get("RAMIA_SANDBOX_HMAC_SECRET","")
IMAGE=os.environ.get("RAMIA_SANDBOX_IMAGE","python:3.12-alpine")
MAX_FILES=8
MAX_FILE_BYTES=128_000
app=FastAPI(title="RAM IA isolated sandbox",docs_url=None,redoc_url=None)
client=docker.from_env()

class FileIn(BaseModel):
    path:str=Field(min_length=1,max_length=120)
    content:str=Field(max_length=MAX_FILE_BYTES)
class ExecuteIn(BaseModel):
    user_id:str=Field(pattern=r"^[0-9a-f-]{36}$")
    argv:list[str]=Field(min_length=1,max_length=8)
    files:list[FileIn]=Field(default_factory=list,max_length=MAX_FILES)
    timeout_seconds:int=Field(default=30,ge=1,le=45)

@app.get("/health")
def health(): return {"status":"ok"}

@app.post("/v1/execute")
async def execute(x:ExecuteIn, request:Request, x_ramia_timestamp:str=Header(), x_ramia_signature:str=Header()):
    if len(SECRET)<32: raise HTTPException(503,"Sandbox authentication is not configured")
    try: stamp=int(x_ramia_timestamp)
    except ValueError: raise HTTPException(401,"Invalid timestamp")
    if abs(int(time.time())-stamp)>60: raise HTTPException(401,"Expired request")
    raw=await request.body()
    expected=hmac.new(SECRET.encode(),x_ramia_timestamp.encode()+b"." + raw,hashlib.sha256).hexdigest()
    if not hmac.compare_digest(expected,x_ramia_signature): raise HTTPException(401,"Invalid signature")
    if not re.fullmatch(r"[a-zA-Z0-9_.-]{1,80}",x.argv[0]) or any(not isinstance(a,str) or len(a)>500 or "\x00" in a for a in x.argv):
        raise HTTPException(422,"Invalid command")
    if x.argv[0] not in {"python","python3"}: raise HTTPException(403,"Only Python execution is enabled")
    for file in x.files:
        if file.path.startswith("/") or ".." in file.path.split("/") or not re.fullmatch(r"[A-Za-z0-9_./-]{1,120}",file.path):
            raise HTTPException(422,"Unsafe workspace path")
    if sum(len(item.content.encode()) for item in x.files)>100_000:
        raise HTTPException(413,"Combined workspace files exceed 100 KB")
    if len({item.path for item in x.files})!=len(x.files):
        raise HTTPException(422,"Duplicate workspace paths")
    name="ramia-job-"+uuid.uuid4().hex[:16]
    container=None
    try:
        import base64
        files_payload=base64.b64encode(json.dumps([item.model_dump() for item in x.files]).encode()).decode()
        args_payload=base64.b64encode(json.dumps(x.argv[1:]).encode()).decode()
        loader=("import os,sys,json,base64,pathlib; "
                "root=pathlib.Path('/work'); root.mkdir(exist_ok=True); "
                "files=json.loads(base64.b64decode(os.environ['RAMIA_FILES_B64'])); "
                "[(root.joinpath(*f['path'].split('/')).parent.mkdir(parents=True,exist_ok=True), "
                "root.joinpath(*f['path'].split('/')).write_text(f['content'],encoding='utf-8')) for f in files]; "
                "args=json.loads(base64.b64decode(os.environ['RAMIA_ARGS_B64'])); "
                "os.execv(sys.executable,[sys.executable,'-I','/work/main.py',*args])")
        container=client.containers.create(
            IMAGE, command=["python","-c",loader], name=name, detach=True,
            network_disabled=True, read_only=True, user="10001:10001",
            mem_limit="256m",nano_cpus=500_000_000,pids_limit=64,cap_drop=["ALL"],
            security_opt=["no-new-privileges:true"],
            tmpfs={"/tmp":"rw,noexec,nosuid,size=16m,uid=10001,gid=10001",
                   "/work":"rw,nosuid,size=32m,uid=10001,gid=10001"},
            working_dir="/work",
            environment={"PYTHONDONTWRITEBYTECODE":"1","RAMIA_FILES_B64":files_payload,"RAMIA_ARGS_B64":args_payload},
            labels={"ramia.sandbox":"true","ramia.user":hashlib.sha256(x.user_id.encode()).hexdigest()[:16]},
        )
        container.start()
        try: result=container.wait(timeout=x.timeout_seconds)
        except Exception:
            container.kill(); raise HTTPException(408,"Execution timed out")
        logs=container.logs(stdout=True,stderr=True).decode("utf-8","replace")[:20_000]
        return {"exit_code":int(result.get("StatusCode",1)),"output":logs,"job_id":name}
    except ImageNotFound: raise HTTPException(503,"Sandbox image is not available on the isolated runner")
    except DockerException: raise HTTPException(503,"Sandbox container runtime error")
    finally:
        try: container.remove(force=True)
        except Exception: pass
