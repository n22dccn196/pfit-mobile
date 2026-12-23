// Synthetic full attention rows with the real compact-guided mask.
// No model weights, UI or action dispatch. Compare against scalar float.
#include <arm_neon.h>
#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <fstream>
#include <vector>
using namespace std;
constexpr int d=128, rows=128;
using V=vector<float>;
template<bool fast> float score(const float* q,const float* k){
  if(!fast){
    float s=0;
    for(int z=0;z<d;++z) s+=q[z]*k[z];
    return s;
  }
  float32x4_t a={},b={},c={},e={};
  for(int z=0;z<d;z+=16){
    a=vfmaq_f32(a,vld1q_f32(q+z),vld1q_f32(k+z));
    b=vfmaq_f32(b,vld1q_f32(q+z+4),vld1q_f32(k+z+4));
    c=vfmaq_f32(c,vld1q_f32(q+z+8),vld1q_f32(k+z+8));
    e=vfmaq_f32(e,vld1q_f32(q+z+12),vld1q_f32(k+z+12));
  }
  return vaddvq_f32(vaddq_f32(vaddq_f32(a,b),vaddq_f32(c,e)));
}
template<bool fast> double run(const V& q,const V& k,const V& v,const vector<int>& group,int state,V& out){
  int n=group.size();
  V s(n);
  fill(out.begin(),out.end(),0);
  auto start=chrono::steady_clock::now();
  for(int row=0;row<rows;++row){
    int i=row*n/rows;
    float peak=-INFINITY;
    for(int j=0;j<n;++j){
      if(i>=state && j>=state && group[i]!=group[j]){s[j]=-INFINITY; continue;}
      s[j]=score<fast>(&q[row*d],&k[j*4*d])/sqrtf(d);
      peak=max(peak,s[j]);
    }
    float sum=0;
    for(int j=0;j<n;++j){
      if(fast && s[j]==-INFINITY)continue;
      float p=expf(s[j]-peak);
      sum+=p;
      for(int z=0;z<d;++z)out[row*d+z]+=p*v[j*4*d+z];
    }
    for(int z=0;z<d;++z)out[row*d+z]/=sum;
  }
  return chrono::duration<double,milli>(chrono::steady_clock::now()-start).count();
}
int main(int argc,char**argv){
  if(argc!=2)return 1;
  ifstream in(argv[1],ios::binary);
  int meta[4];
  if(!in.read((char*)meta,sizeof meta)||meta[0]!=2689||meta[1]!=1521)return 2;
  int n=meta[0];
  vector<int> g(n);
  in.seekg(n*4,ios::cur);
  if(!in.read((char*)g.data(),n*4))return 3;
  V q(rows*d),k(n*4*d),v(k.size()),a(q.size()),b(q.size());
  unsigned seed=42;
  for(auto p:{&q,&k,&v})for(float &x:*p){seed=1664525u*seed+1013904223u;x=float(seed>>8)/8388608.f-1;}
  for(int r=0;r<7;r++){
    double x,y;
    if(r%2)y=run<true>(q,k,v,g,meta[1],b);
    x=run<false>(q,k,v,g,meta[1],a);
    if(!(r%2))y=run<true>(q,k,v,g,meta[1],b);
    double err=0,norm=0;
    for(size_t i=0;i<a.size();i++){err+=pow(a[i]-b[i],2);norm+=pow(a[i],2);}
    printf("scalar_ms=%.3f neon_ms=%.3f relative_l2=%.8g\n",x,y,sqrt(err/norm));
    if(!(sqrt(err/norm)<1e-5))return 4;
  }
}
