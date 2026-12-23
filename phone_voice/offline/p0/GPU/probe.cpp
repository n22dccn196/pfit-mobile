#include <android/NeuralNetworks.h>
#include <vulkan/vulkan.h>
#include <cstdio>
int main() {
  uint32_t n=0;
  VkResult vr=vkEnumerateInstanceExtensionProperties(nullptr,&n,nullptr);
  std::printf("vulkan_loader_result=%d extensions=%u\n", (int)vr,n);
  ANeuralNetworksDevice* d=nullptr;
  int rc=ANeuralNetworks_getDevice(0,&d);
  std::printf("nnapi_get_device_0=%d device=%p\n",rc,(void*)d);
  if(d){const char *name=nullptr,*version=nullptr; ANeuralNetworksDevice_getName(d,&name); ANeuralNetworksDevice_getVersion(d,&version); std::printf("nnapi_name=%s version=%s\n",name?name:"?",version?version:"?");}
  return 0;
}
