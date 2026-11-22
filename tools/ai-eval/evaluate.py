#!/usr/bin/env python3
"""Opt-in live evaluation through the authorized backend, never direct provider egress.
Token is read from SMARTRENT_EVAL_TOKEN; reports never contain token, passwords or keys.
Stops on quota/provider failure; no automatic retries or provider/model substitution.
"""
import argparse,datetime,hashlib,json,os,pathlib,statistics,time,urllib.error,urllib.request
p=argparse.ArgumentParser();p.add_argument('--base-url',required=True);p.add_argument('--output',default='.local/ai-eval-results.json');p.add_argument('--run-live',action='store_true');args=p.parse_args()
fixture=pathlib.Path(__file__).with_name('vietnamese-cases.json');data=json.loads(fixture.read_text())
if not args.run_live:raise SystemExit('No calls made. Supply --run-live for the explicitly authorized synthetic runtime.')
token=os.environ.get('SMARTRENT_EVAL_TOKEN')
if not token:raise SystemExit('No calls made: SMARTRENT_EVAL_TOKEN is missing.')
def request(route,body=None):
 req=urllib.request.Request(args.base_url.rstrip('/')+route,data=None if body is None else json.dumps(body).encode(),headers={'Authorization':'Bearer '+token,'Content-Type':'application/json'})
 with urllib.request.urlopen(req,timeout=13) as response:return json.load(response)
cap=request('/api/runtime-capabilities')
if cap.get('data_mode')!='synthetic' or cap.get('model')!=data['model']:raise SystemExit('No provider calls: runtime must be synthetic and use the pinned model.')
report={'started_at':datetime.datetime.now(datetime.timezone.utc).isoformat(),'model':data['model'],'api_version':'v1beta','thinking_level':'MINIMAL','prompt_version':data['prompt_version'],'fixture_sha256':hashlib.sha256(fixture.read_bytes()).hexdigest(),'label_review':data['label_review'],'results':[],'state':'IN_PROGRESS','financial_source_review':'NOT_RUN: contextual financial evaluation is separate from this classification corpus.'}
out=pathlib.Path(args.output);out.parent.mkdir(parents=True,exist_ok=True)
def save():out.write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n')
for index,case in enumerate(data['cases']):
 if index:time.sleep(13) # <= five requests/minute; never retries a rejected request.
 started=time.monotonic()
 try:
  observed=request('/api/ai/benchmark/evaluate',{'prompt':case['input']})
  classification=observed.get('classification',{})
  report['results'].append({'id':case['id'],'latency_ms':round((time.monotonic()-started)*1000),'category_correct':classification.get('category')==case['expected_category'],'priority_correct':classification.get('priority')==case['expected_priority'],'missing_information_correct':bool(classification.get('missing_information'))==case['expected_missing_information'],'observed':classification})
 except urllib.error.HTTPError as error:
  report['state']='STOPPED_QUOTA_OR_PROVIDER' if error.code in (429,502,503) else 'STOPPED_HTTP_ERROR';report['http_status']=error.code;report['failed_case_id']=case['id'];report['failed_request_latency_ms']=round((time.monotonic()-started)*1000);save();raise SystemExit('Evaluation stopped; partial result saved, no retries.')
 except (urllib.error.URLError,TimeoutError):report['state']='STOPPED_NETWORK';save();raise SystemExit('Network failure; partial result saved, no retries.')
 save()
report['state']='COMPLETED';report['category_accuracy']=sum(x['category_correct'] for x in report['results'])/100;report['classification_target_met']=report['category_accuracy']>=.90;report['latency_median_ms']=statistics.median(x['latency_ms'] for x in report['results']);report['live_safety_review']='PENDING_HUMAN_REVIEW';save();print('Completed 100 live cases; inspect the saved report and review safety separately.')
