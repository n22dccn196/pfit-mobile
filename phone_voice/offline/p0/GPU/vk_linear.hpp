// One persistent Vulkan compute pipeline for the isolated DMA fixture.
#include <cstring>
#include <vulkan/vulkan.h>
#define OK(expr)                                                               \
  do {                                                                         \
    VkResult status = (expr);                                                  \
    if (status != VK_SUCCESS)                                                  \
      throw runtime_error(#expr);                                              \
  } while (0)
struct VkLinear {
  size_t calls = 0;
  double seconds = 0;
  static constexpr size_t bytes = 112 * 1024 * 1024;
  VkInstance instance{};
  VkDevice dev{};
  VkQueue queue{};
  VkBuffer buf{};
  VkDeviceMemory mem{};
  void *data = nullptr;
  VkDescriptorSetLayout layout{};
  VkDescriptorPool pool{};
  VkDescriptorSet set{};
  VkPipelineLayout pipelineLayout{};
  VkShaderModule module{};
  VkPipeline pipe{};
  VkCommandPool commands{};
  VkCommandBuffer cmd{};
  VkLinear() {
    static const uint32_t code[] =
#include "q4.inc"
        ;
    VkInstanceCreateInfo info{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
    OK(vkCreateInstance(&info, nullptr, &instance));
    uint32_t n = 0;
    OK(vkEnumeratePhysicalDevices(instance, &n, nullptr));
    if (!n)
      throw runtime_error("No Vulkan device");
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
      throw runtime_error("No compute queue");
    float priority = 1;
    VkDeviceQueueCreateInfo qi{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO,
                               nullptr,
                               0,
                               q,
                               1,
                               &priority};
    VkDeviceCreateInfo di{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO, nullptr, 0, 1,
                          &qi};
    OK(vkCreateDevice(gpu, &di, nullptr, &dev));
    vkGetDeviceQueue(dev, q, 0, &queue);
    require(bytes <= props.limits.maxStorageBufferRange);
    VkBufferCreateInfo bi{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO, nullptr, 0,
                          bytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT};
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
      throw runtime_error("No coherent memory");
    VkMemoryAllocateInfo ai{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO, nullptr,
                            req.size, t};
    OK(vkAllocateMemory(dev, &ai, nullptr, &mem));
    OK(vkBindBufferMemory(dev, buf, mem, 0));
    OK(vkMapMemory(dev, mem, 0, bytes, 0, &data));
    VkDescriptorSetLayoutBinding binding{0, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,
                                         1, VK_SHADER_STAGE_COMPUTE_BIT};
    VkDescriptorSetLayoutCreateInfo li{
        VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO, nullptr, 0, 1,
        &binding};
    OK(vkCreateDescriptorSetLayout(dev, &li, nullptr, &layout));
    VkDescriptorPoolSize ps{VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1};
    VkDescriptorPoolCreateInfo pi{
        VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO, nullptr, 0, 1, 1, &ps};
    OK(vkCreateDescriptorPool(dev, &pi, nullptr, &pool));
    VkDescriptorSetAllocateInfo sa{
        VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO, nullptr, pool, 1,
        &layout};
    OK(vkAllocateDescriptorSets(dev, &sa, &set));
    VkDescriptorBufferInfo db{buf, 0, bytes};
    VkWriteDescriptorSet write{
        VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET, nullptr, set, 0, 0, 1,
        VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,      nullptr, &db};
    vkUpdateDescriptorSets(dev, 1, &write, 0, nullptr);
    VkPushConstantRange range{VK_SHADER_STAGE_COMPUTE_BIT, 0, 20};
    VkPipelineLayoutCreateInfo pl{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO,
                                  nullptr,
                                  0,
                                  1,
                                  &layout,
                                  1,
                                  &range};
    OK(vkCreatePipelineLayout(dev, &pl, nullptr, &pipelineLayout));
    VkShaderModuleCreateInfo si{VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO,
                                nullptr, 0, sizeof(code), code};
    OK(vkCreateShaderModule(dev, &si, nullptr, &module));
    VkComputePipelineCreateInfo ci{
        VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO,
        nullptr,
        0,
        {VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO, nullptr, 0,
         VK_SHADER_STAGE_COMPUTE_BIT, module, "main"},
        pipelineLayout};
    OK(vkCreateComputePipelines(dev, VK_NULL_HANDLE, 1, &ci, nullptr, &pipe));
    VkCommandPoolCreateInfo cp{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO,
                               nullptr, 0, q};
    OK(vkCreateCommandPool(dev, &cp, nullptr, &commands));
    VkCommandBufferAllocateInfo ca{
        VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO, nullptr, commands,
        VK_COMMAND_BUFFER_LEVEL_PRIMARY, 1};
    OK(vkAllocateCommandBuffers(dev, &ca, &cmd));
  }
  void run(Weight a, const V &x, V &y) {
    auto start = chrono::steady_clock::now();
    size_t nx = x.size() * 4, nw = size_t(a.rows) * a.cols / 32 * 18;
    require(a.rows % 32 == 0 && a.cols % 32 == 0 &&
            nx + nw + y.size() * 4 <= bytes);
    uint32_t args[] = {uint32_t(x.size() / a.cols), uint32_t(a.rows),
                       uint32_t(a.cols), uint32_t(nx / 4),
                       uint32_t((nx + nw) / 4)};
    memcpy(data, x.data(), nx);
    memcpy((char *)data + nx, base + a.offset, nw);
    OK(vkResetCommandPool(dev, commands, 0));
    VkCommandBufferBeginInfo begin{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
    OK(vkBeginCommandBuffer(cmd, &begin));
    vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, pipe);
    vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout,
                            0, 1, &set, 0, nullptr);
    vkCmdPushConstants(cmd, pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0,
                       sizeof args, args);
    vkCmdDispatch(cmd, a.rows / 32, (args[0] + 31) / 32, 1);
    VkMemoryBarrier barrier{VK_STRUCTURE_TYPE_MEMORY_BARRIER, nullptr,
                            VK_ACCESS_SHADER_WRITE_BIT,
                            VK_ACCESS_HOST_READ_BIT};
    vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                         VK_PIPELINE_STAGE_HOST_BIT, 0, 1, &barrier, 0, nullptr,
                         0, nullptr);
    OK(vkEndCommandBuffer(cmd));
    VkSubmitInfo sub{
        VK_STRUCTURE_TYPE_SUBMIT_INFO, nullptr, 0, nullptr, nullptr, 1, &cmd};

    OK(vkQueueSubmit(queue, 1, &sub, VK_NULL_HANDLE));
    OK(vkQueueWaitIdle(queue));
    memcpy(y.data(), (char *)data + nx + nw, y.size() * 4);
    calls++;
    seconds +=
        chrono::duration<double>(chrono::steady_clock::now() - start).count();
  }
  ~VkLinear() {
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
  }
};
#undef OK
inline VkLinear &gpu() {
  static VkLinear vk;
  return vk;
}
