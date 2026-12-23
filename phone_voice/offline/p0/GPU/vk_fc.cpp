// Standalone one-shot Vulkan compute probe. All resources are process-local.
#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <fstream>
#include <vector>
#include <vulkan/vulkan.h>
using namespace std;
#define OK(expr)                                                               \
  do {                                                                         \
    auto rc = (expr);                                                          \
    if (rc != VK_SUCCESS) {                                                    \
      printf("%s failed %d\n", #expr, rc);                                     \
      return 1;                                                                \
    }                                                                          \
  } while (0)
int main() {
  ifstream f("fc.spv", ios::binary | ios::ate);
  if (!f || f.tellg() <= 0)
    return 2;
  vector<uint32_t> code(size_t(f.tellg()) / 4);
  f.seekg(0);
  f.read((char *)code.data(), code.size() * 4);
  VkInstanceCreateInfo info{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
  VkInstance instance;
  OK(vkCreateInstance(&info, nullptr, &instance));
  uint32_t n = 0;
  OK(vkEnumeratePhysicalDevices(instance, &n, nullptr));
  if (!n)
    return 3;
  vector<VkPhysicalDevice> devices(n);
  OK(vkEnumeratePhysicalDevices(instance, &n, devices.data()));
  auto gpu = devices[0];
  VkPhysicalDeviceProperties props;
  vkGetPhysicalDeviceProperties(gpu, &props);
  printf("%s\n", props.deviceName);
  vkGetPhysicalDeviceQueueFamilyProperties(gpu, &n, nullptr);
  vector<VkQueueFamilyProperties> qs(n);
  vkGetPhysicalDeviceQueueFamilyProperties(gpu, &n, qs.data());
  uint32_t q = 0;
  while (q < n && !(qs[q].queueFlags & VK_QUEUE_COMPUTE_BIT))
    q++;
  if (q == n)
    return 4;
  float priority = 1;
  VkDeviceQueueCreateInfo qi{
      VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO, nullptr, 0, q, 1, &priority};
  VkDeviceCreateInfo di{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO, nullptr, 0, 1,
                        &qi};
  VkDevice dev;
  OK(vkCreateDevice(gpu, &di, nullptr, &dev));
  VkQueue queue;
  vkGetDeviceQueue(dev, q, 0, &queue);
  constexpr size_t bytes = (16384 + 524288 + 2048) * 4;
  VkBufferCreateInfo bi{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO, nullptr, 0, bytes,
                        VK_BUFFER_USAGE_STORAGE_BUFFER_BIT};
  VkBuffer buf;
  OK(vkCreateBuffer(dev, &bi, nullptr, &buf));
  VkMemoryRequirements req;
  vkGetBufferMemoryRequirements(dev, buf, &req);
  VkPhysicalDeviceMemoryProperties mp;
  vkGetPhysicalDeviceMemoryProperties(gpu, &mp);
  unsigned t = 0;
  auto flags = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT |
               VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
  while (t < mp.memoryTypeCount &&
         (!(req.memoryTypeBits & (1u << t)) ||
          (mp.memoryTypes[t].propertyFlags & flags) != flags))
    t++;
  if (t == mp.memoryTypeCount)
    return 5;
  VkMemoryAllocateInfo ai{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO, nullptr,
                          req.size, t};
  VkDeviceMemory mem;
  OK(vkAllocateMemory(dev, &ai, nullptr, &mem));
  OK(vkBindBufferMemory(dev, buf, mem, 0));
  void *data;
  OK(vkMapMemory(dev, mem, 0, bytes, 0, &data));
  float *x = (float *)data, *w = x + 16384, *y = w + 524288;
  for (int i = 0; i < 16384; i++)
    x[i] = (i % 11 - 5) / 16.f;
  for (int i = 0; i < 524288; i++)
    w[i] = (i % 17 - 8) / 32.f;
  fill(y, y + 2048, NAN);
  VkDescriptorSetLayoutBinding binding{0, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1,
                                       VK_SHADER_STAGE_COMPUTE_BIT};
  VkDescriptorSetLayoutCreateInfo li{
      VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO, nullptr, 0, 1,
      &binding};
  VkDescriptorSetLayout layout;
  OK(vkCreateDescriptorSetLayout(dev, &li, nullptr, &layout));
  VkDescriptorPoolSize ps{VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1};
  VkDescriptorPoolCreateInfo pi{
      VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO, nullptr, 0, 1, 1, &ps};
  VkDescriptorPool pool;
  OK(vkCreateDescriptorPool(dev, &pi, nullptr, &pool));
  VkDescriptorSetAllocateInfo sa{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO,
                                 nullptr, pool, 1, &layout};
  VkDescriptorSet set;
  OK(vkAllocateDescriptorSets(dev, &sa, &set));
  VkDescriptorBufferInfo db{buf, 0, bytes};
  VkWriteDescriptorSet write{
      VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET, nullptr, set, 0, 0, 1,
      VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,      nullptr, &db};
  vkUpdateDescriptorSets(dev, 1, &write, 0, nullptr);
  VkPipelineLayoutCreateInfo pl{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO,
                                nullptr, 0, 1, &layout};
  VkPipelineLayout pipelineLayout;
  OK(vkCreatePipelineLayout(dev, &pl, nullptr, &pipelineLayout));
  VkShaderModuleCreateInfo si{VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO,
                              nullptr, 0, code.size() * 4, code.data()};
  VkShaderModule module;
  OK(vkCreateShaderModule(dev, &si, nullptr, &module));
  VkComputePipelineCreateInfo ci{
      VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO,
      nullptr,
      0,
      {VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO, nullptr, 0,
       VK_SHADER_STAGE_COMPUTE_BIT, module, "main"},
      pipelineLayout};
  VkPipeline pipe;
  OK(vkCreateComputePipelines(dev, VK_NULL_HANDLE, 1, &ci, nullptr, &pipe));
  VkCommandPoolCreateInfo cp{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO,
                             nullptr, 0, q};
  VkCommandPool commands;
  OK(vkCreateCommandPool(dev, &cp, nullptr, &commands));
  VkCommandBufferAllocateInfo ca{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO,
                                 nullptr, commands,
                                 VK_COMMAND_BUFFER_LEVEL_PRIMARY, 1};
  VkCommandBuffer cmd;
  OK(vkAllocateCommandBuffers(dev, &ca, &cmd));
  VkCommandBufferBeginInfo begin{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
  OK(vkBeginCommandBuffer(cmd, &begin));
  vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, pipe);
  vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout,
                          0, 1, &set, 0, nullptr);
  vkCmdDispatch(cmd, 32, 1, 1);
  VkMemoryBarrier barrier{VK_STRUCTURE_TYPE_MEMORY_BARRIER, nullptr,
                          VK_ACCESS_SHADER_WRITE_BIT, VK_ACCESS_HOST_READ_BIT};
  vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                       VK_PIPELINE_STAGE_HOST_BIT, 0, 1, &barrier, 0, nullptr,
                       0, nullptr);
  OK(vkEndCommandBuffer(cmd));
  VkSubmitInfo sub{
      VK_STRUCTURE_TYPE_SUBMIT_INFO, nullptr, 0, nullptr, nullptr, 1, &cmd};
  auto start = chrono::steady_clock::now();
  OK(vkQueueSubmit(queue, 1, &sub, VK_NULL_HANDLE));
  OK(vkQueueWaitIdle(queue));
  double ms =
      chrono::duration<double, milli>(chrono::steady_clock::now() - start)
          .count();
  float err = 0;
  for (int i = 0; i < 2048; i++) {
    float s = 0;
    for (int j = 0; j < 2048; j++)
      s += x[i / 256 * 2048 + j] * w[i % 256 * 2048 + j];
    if (!isfinite(y[i]))
      return 6;
    err = max(err, fabs(s - y[i]));
  }
  printf("Vulkan FC submit_wait_ms=%.3f max_abs_error=%g\n", ms, err);
  vkDestroyCommandPool(dev, commands, nullptr);
  vkDestroyPipeline(dev, pipe, nullptr);
  vkDestroyShaderModule(dev, module, nullptr);
  vkDestroyPipelineLayout(dev, pipelineLayout, nullptr);
  vkDestroyDescriptorPool(dev, pool, nullptr);
  vkDestroyDescriptorSetLayout(dev, layout, nullptr);
  vkUnmapMemory(dev, mem);
  vkDestroyBuffer(dev, buf, nullptr);
  vkFreeMemory(dev, mem, nullptr);
  vkDestroyDevice(dev, nullptr);
  vkDestroyInstance(instance, nullptr);
  return err > 0.001;
}
